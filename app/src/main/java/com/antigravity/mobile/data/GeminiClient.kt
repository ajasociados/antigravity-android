package com.antigravity.mobile.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun verifyConnection(apiKey: String, modelId: String): Result<String> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val trimmed = apiKey.trim()
            if (trimmed.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Ingresa una API Key primero."))
            }
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$modelId?key=$trimmed")
                .get()
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        Result.success("Conexión exitosa con $modelId")
                    } else {
                        Result.failure(RuntimeException(parseErrorMessage(body, response.code)))
                    }
                }
            } catch (e: Exception) {
                Result.failure(
                    RuntimeException("Sin conexión: ${e.localizedMessage ?: "verifica tu red"}")
                )
            }
        }

    suspend fun fetchAvailableModels(apiKey: String): Result<List<GeminiModelOption>> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val trimmed = apiKey.trim()
            if (trimmed.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("API Key vacía."))
            }
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?key=$trimmed")
                .get()
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            RuntimeException(parseErrorMessage(body, response.code))
                        )
                    }
                    val root = JSONObject(body)
                    val modelsJson = root.optJSONArray("models") ?: JSONArray()
                    val parsed = buildList {
                        for (i in 0 until modelsJson.length()) {
                            val m = modelsJson.getJSONObject(i)
                            val rawName = m.optString("name", "")
                            val id = rawName.removePrefix("models/")
                            if (!id.startsWith("gemini-")) continue
                            val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                            val supportsGenerate = (0 until methods.length()).any {
                                methods.optString(it) == "generateContent"
                            }
                            if (!supportsGenerate) continue
                            val displayName = m.optString("displayName", id).ifBlank { id }
                            val description = m.optString("description", "").take(90)
                            add(
                                GeminiModelOption(
                                    id = id,
                                    displayName = displayName,
                                    description = description.ifBlank { id }
                                )
                            )
                        }
                    }.sortedByDescending { it.id }
                    if (parsed.isEmpty()) {
                        Result.failure(RuntimeException("No se encontraron modelos Gemini compatibles."))
                    } else {
                        Result.success(parsed)
                    }
                }
            } catch (e: Exception) {
                Result.failure(
                    RuntimeException("Sin conexión: ${e.localizedMessage ?: "verifica tu red"}")
                )
            }
        }

    /**
     * Envía el historial completo a Gemini usando Server-Sent Events (SSE)
     * para emitir fragmentos de texto en tiempo real.
     */
    fun streamMessage(
        apiKey: String,
        modelId: String,
        expertMode: ExpertMode,
        customSystemPrompt: String,
        history: List<ChatMessage>
    ): Flow<String> = flow {
        if (apiKey.isBlank()) {
            throw IllegalStateException("Falta tu Gemini API Key. Configúrala en Ajustes (ícono de engranaje).")
        }

        val systemInstructionText = buildString {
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

        val contentsArray = JSONArray()
        for (msg in history) {
            val role = if (msg.role == MessageRole.USER) "user" else "model"
            val parts = JSONArray()
            if (msg.text.isNotBlank()) {
                parts.put(JSONObject().put("text", msg.text))
            }
            if (!msg.imageBase64.isNullOrBlank()) {
                parts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", msg.imageBase64)
                    )
                )
            }
            if (parts.length() > 0) {
                contentsArray.put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", parts)
                )
            }
        }

        val payload = JSONObject()
            .put(
                "system_instruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstructionText))
                )
            )
            .put("contents", contentsArray)
            .put(
                "generationConfig",
                JSONObject().put("temperature", 0.3)
            )

        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse&key=${apiKey.trim()}"

        val request = Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val call = client.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val bodyString = response.body?.string().orEmpty()
                    throw RuntimeException(parseErrorMessage(bodyString, response.code))
                }

                val source = response.body?.source()
                    ?: throw RuntimeException("Respuesta vacía del servidor.")

                var emittedAnything = false
                while (!source.exhausted()) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (line.startsWith("data:")) {
                        val jsonPart = line.removePrefix("data:").trim()
                        if (jsonPart.isNotEmpty() && jsonPart != "[DONE]") {
                            val chunk = parseResponseText(jsonPart)
                            if (chunk.isNotEmpty()) {
                                emittedAnything = true
                                emit(chunk)
                            }
                        }
                    }
                }

                if (!emittedAnything) {
                    throw RuntimeException("Gemini devolvió una respuesta vacía.")
                }
            }
        } finally {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    private fun parseResponseText(body: String): String {
        val root = JSONObject(body)
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val content = candidates.getJSONObject(0).optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val text = parts.getJSONObject(i).optString("text", "")
            if (text.isNotEmpty()) {
                sb.append(text)
            }
        }
        return sb.toString()
    }

    private fun parseErrorMessage(body: String, code: Int): String {
        return try {
            val err = JSONObject(body).optJSONObject("error")
            val msg = err?.optString("message").orEmpty()
            when {
                code == 400 || code == 401 || code == 403 ->
                    "Error de API Key o permisos ($code): $msg"
                code == 429 ->
                    "Límite de uso alcanzado (429). Intenta en unos segundos o cambia a Flash."
                msg.isNotBlank() -> "Error $code: $msg"
                else -> "Error HTTP $code al consultar Gemini."
            }
        } catch (_: Exception) {
            "Error HTTP $code al consultar Gemini."
        }
    }
}
