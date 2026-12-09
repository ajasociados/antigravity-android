package com.antigravity.mobile.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Cliente unificado con streaming SSE para Google Gemini, OpenAI,
 * Anthropic Claude y APIs compatibles (OpenRouter, Groq, Ollama, etc.).
 */
class MultiLlmClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val geminiFallback = GeminiClient()

    private fun buildSystemPrompt(expertMode: ExpertMode, customSystemPrompt: String): String {
        return buildString {
            append(
                "Eres Antigravity, un asistente experto de programación y diagnóstico técnico en español. " +
                    "El usuario suele escribir desde su teléfono (por ejemplo, probando código en su carro) " +
                    "y necesita respuestas directas, claras y accionables. " +
                    "Cuando revises o corrijas código: " +
                    "1) Señala la causa exacta del problema de forma breve. " +
                    "2) Entrega el código corregido en bloques Markdown ```lenguaje ... ``` listos para copiar y pegar. " +
                    "3) Evita rodeos innecesarios."
            )
            append("\n\nModo activo (${expertMode.label}): ${expertMode.instruction}")
            if (customSystemPrompt.isNotBlank()) {
                append("\n\nInstrucciones adicionales del usuario:\n")
                append(customSystemPrompt.trim())
            }
        }
    }

    suspend fun verifyConnection(
        provider: LlmProvider,
        apiKey: String,
        modelId: String,
        customBaseUrl: String
    ): Result<String> {
        val trimmedKey = apiKey.trim()
        if (trimmedKey.isBlank()) {
            return Result.failure(IllegalArgumentException("Ingresa una API Key para ${provider.label}."))
        }
        return when (provider) {
            LlmProvider.GEMINI -> geminiFallback.verifyConnection(trimmedKey, modelId)
            LlmProvider.OPENAI, LlmProvider.OPENAI_COMPATIBLE ->
                verifyOpenAiCompatible(provider, trimmedKey, modelId, customBaseUrl)
            LlmProvider.ANTHROPIC -> verifyAnthropic(trimmedKey, modelId)
        }
    }

    suspend fun fetchGeminiModels(apiKey: String): Result<List<GeminiModelOption>> {
        return geminiFallback.fetchAvailableModels(apiKey)
    }

    fun streamChat(
        provider: LlmProvider,
        apiKey: String,
        modelId: String,
        customBaseUrl: String,
        expertMode: ExpertMode,
        customSystemPrompt: String,
        history: List<ChatMessage>
    ): Flow<String> {
        return when (provider) {
            LlmProvider.GEMINI -> geminiFallback.streamMessage(
                apiKey = apiKey,
                modelId = modelId,
                expertMode = expertMode,
                customSystemPrompt = customSystemPrompt,
                history = history
            )
            LlmProvider.OPENAI, LlmProvider.OPENAI_COMPATIBLE -> streamOpenAiCompatible(
                provider = provider,
                apiKey = apiKey,
                modelId = modelId,
                baseUrl = if (provider == LlmProvider.OPENAI) {
                    provider.defaultBaseUrl
                } else {
                    customBaseUrl
                },
                systemPrompt = buildSystemPrompt(expertMode, customSystemPrompt),
                history = history
            )
            LlmProvider.ANTHROPIC -> streamAnthropic(
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = buildSystemPrompt(expertMode, customSystemPrompt),
                history = history
            )
        }
    }

    private suspend fun verifyOpenAiCompatible(
        provider: LlmProvider,
        apiKey: String,
        modelId: String,
        customBaseUrl: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val base = (if (provider == LlmProvider.OPENAI) provider.defaultBaseUrl else customBaseUrl)
            .trim()
            .trimEnd('/')
        val req = Request.Builder()
            .url("$base/models")
            .header("Authorization", "Bearer $apiKey")
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success("Conexión exitosa con ${provider.label} ($modelId)")
                } else {
                    val body = resp.body?.string().orEmpty()
                    Result.failure(RuntimeException(extractGenericError(body, resp.code)))
                }
            }
        } catch (e: Exception) {
            Result.failure(RuntimeException("Error de red: ${e.localizedMessage}"))
        }
    }

    private suspend fun verifyAnthropic(apiKey: String, modelId: String): Result<String> =
        withContext(Dispatchers.IO) {
            val payload = JSONObject()
                .put("model", modelId)
                .put("max_tokens", 8)
                .put(
                    "messages",
                    JSONArray().put(
                        JSONObject().put("role", "user").put("content", "ping")
                    )
                )
            val req = Request.Builder()
                .url("${LlmProvider.ANTHROPIC.defaultBaseUrl}/messages")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        Result.success("Conexión exitosa con Anthropic ($modelId)")
                    } else {
                        val body = resp.body?.string().orEmpty()
                        Result.failure(RuntimeException(extractGenericError(body, resp.code)))
                    }
                }
            } catch (e: Exception) {
                Result.failure(RuntimeException("Error de red: ${e.localizedMessage}"))
            }
        }

    private fun streamOpenAiCompatible(
        provider: LlmProvider,
        apiKey: String,
        modelId: String,
        baseUrl: String,
        systemPrompt: String,
        history: List<ChatMessage>
    ): Flow<String> = flow {
        if (apiKey.isBlank()) {
            throw IllegalStateException("Falta tu API Key de ${provider.label} en Ajustes.")
        }
        val normalizedBase = baseUrl.trim().trimEnd('/')
        if (normalizedBase.isBlank()) {
            throw IllegalStateException("Falta la URL base del proveedor en Ajustes.")
        }

        val messagesJson = JSONArray()
        messagesJson.put(JSONObject().put("role", "system").put("content", systemPrompt))

        for (msg in history) {
            val role = if (msg.role == MessageRole.USER) "user" else "assistant"
            if (!msg.imageBase64.isNullOrBlank() && role == "user") {
                val parts = JSONArray()
                if (msg.text.isNotBlank()) {
                    parts.put(JSONObject().put("type", "text").put("text", msg.text))
                }
                parts.put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,${msg.imageBase64}")
                        )
                )
                messagesJson.put(JSONObject().put("role", role).put("content", parts))
            } else if (msg.text.isNotBlank()) {
                messagesJson.put(JSONObject().put("role", role).put("content", msg.text))
            }
        }

        val payload = JSONObject()
            .put("model", modelId.trim())
            .put("stream", true)
            .put("temperature", 0.3)
            .put("messages", messagesJson)

        val req = Request.Builder()
            .url("$normalizedBase/chat/completions")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val call = client.newCall(req)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    throw RuntimeException(extractGenericError(body, resp.code))
                }
                val source = resp.body?.source() ?: throw RuntimeException("Respuesta vacía.")
                var emitted = false
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val jsonPart = line.removePrefix("data:").trim()
                    if (jsonPart.isEmpty() || jsonPart == "[DONE]") continue
                    val root = runCatching { JSONObject(jsonPart) }.getOrNull() ?: continue
                    val choices = root.optJSONArray("choices") ?: continue
                    if (choices.length() == 0) continue
                    val delta = choices.getJSONObject(0).optJSONObject("delta") ?: continue
                    val chunk = delta.optString("content", "")
                    if (chunk.isNotEmpty()) {
                        emitted = true
                        emit(chunk)
                    }
                }
                if (!emitted) throw RuntimeException("El modelo devolvió una respuesta vacía.")
            }
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun streamAnthropic(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        history: List<ChatMessage>
    ): Flow<String> = flow {
        if (apiKey.isBlank()) {
            throw IllegalStateException("Falta tu API Key de Anthropic en Ajustes.")
        }

        val messagesJson = JSONArray()
        for (msg in history) {
            val role = if (msg.role == MessageRole.USER) "user" else "assistant"
            if (!msg.imageBase64.isNullOrBlank() && role == "user") {
                val contentArr = JSONArray()
                contentArr.put(
                    JSONObject()
                        .put("type", "image")
                        .put(
                            "source",
                            JSONObject()
                                .put("type", "base64")
                                .put("media_type", "image/jpeg")
                                .put("data", msg.imageBase64)
                        )
                )
                if (msg.text.isNotBlank()) {
                    contentArr.put(JSONObject().put("type", "text").put("text", msg.text))
                }
                messagesJson.put(JSONObject().put("role", role).put("content", contentArr))
            } else if (msg.text.isNotBlank()) {
                messagesJson.put(JSONObject().put("role", role).put("content", msg.text))
            }
        }

        val payload = JSONObject()
            .put("model", modelId.trim())
            .put("max_tokens", 4096)
            .put("stream", true)
            .put("system", systemPrompt)
            .put("messages", messagesJson)

        val req = Request.Builder()
            .url("${LlmProvider.ANTHROPIC.defaultBaseUrl}/messages")
            .header("x-api-key", apiKey.trim())
            .header("anthropic-version", "2023-06-01")
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val call = client.newCall(req)
        try {
            call.execute().use { resp ->
                if (!resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    throw RuntimeException(extractGenericError(body, resp.code))
                }
                val source = resp.body?.source() ?: throw RuntimeException("Respuesta vacía.")
                var emitted = false
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val jsonPart = line.removePrefix("data:").trim()
                    if (jsonPart.isEmpty()) continue
                    val root = runCatching { JSONObject(jsonPart) }.getOrNull() ?: continue
                    if (root.optString("type") == "content_block_delta") {
                        val delta = root.optJSONObject("delta") ?: continue
                        val chunk = delta.optString("text", "")
                        if (chunk.isNotEmpty()) {
                            emitted = true
                            emit(chunk)
                        }
                    }
                }
                if (!emitted) throw RuntimeException("Claude devolvió una respuesta vacía.")
            }
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun extractGenericError(body: String, code: Int): String {
        return try {
            val root = JSONObject(body)
            val errObj = root.optJSONObject("error")
            val msg = errObj?.optString("message").orEmpty()
            if (msg.isNotBlank()) "Error $code: $msg" else "Error HTTP $code"
        } catch (_: Exception) {
            "Error HTTP $code"
        }
    }
}
