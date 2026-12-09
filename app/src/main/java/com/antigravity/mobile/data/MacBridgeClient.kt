package com.antigravity.mobile.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class BridgeFileEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val size: Long
)

data class BridgeConversationDetail(
    val id: String,
    val title: String,
    val runState: String,
    val messages: List<ChatMessage>
)

class MacBridgeClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        return "http://$trimmed"
    }

    suspend fun verifyBridge(baseUrl: String, token: String): Result<String> =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank() || token.isBlank()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Ingresa la URL del puente y el Token.")
                )
            }
            val url = "${normalizeBaseUrl(baseUrl)}/health"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${token.trim()}")
                .get()
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            RuntimeException(parseError(body, resp.code))
                        )
                    }
                    val obj = JSONObject(body)
                    val lsConnected = obj.optBoolean("lsConnected", false)
                    val suffix = if (lsConnected) {
                        "Antigravity activo en Mac"
                    } else {
                        "solo lectura de historial"
                    }
                    Result.success("Puente conectado ($suffix)")
                }
            } catch (e: Exception) {
                Result.failure(
                    RuntimeException("No se pudo conectar a la Mac: ${e.localizedMessage ?: "verifica Tailscale/Wi-Fi"}")
                )
            }
        }

    suspend fun listConversations(baseUrl: String, token: String): Result<List<ChatSession>> =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank() || token.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Configura la URL y el Token del Puente Mac en Ajustes.")
                )
            }
            val url = "${normalizeBaseUrl(baseUrl)}/conversations"
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${token.trim()}")
                .get()
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            RuntimeException(parseError(body, resp.code))
                        )
                    }
                    val root = JSONObject(body)
                    val array = root.optJSONArray("conversations")
                    val list = buildList {
                        if (array != null) {
                            for (i in 0 until array.length()) {
                                val obj = array.getJSONObject(i)
                                add(
                                    ChatSession(
                                        id = obj.optString("id"),
                                        title = obj.optString("title", "Conversación Mac"),
                                        updatedAt = System.currentTimeMillis() - i * 1000L,
                                        messages = emptyList()
                                    )
                                )
                            }
                        }
                    }
                    Result.success(list)
                }
            } catch (e: Exception) {
                Result.failure(
                    RuntimeException("Error al listar conversaciones de la Mac: ${e.localizedMessage}")
                )
            }
        }

    suspend fun getConversation(
        baseUrl: String,
        token: String,
        conversationId: String
    ): Result<BridgeConversationDetail> = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/conversations/$conversationId"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${token.trim()}")
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(RuntimeException(parseError(body, resp.code)))
                }
                val root = JSONObject(body)
                val msgsJson = root.optJSONArray("messages")
                val messages = buildList {
                    if (msgsJson != null) {
                        for (i in 0 until msgsJson.length()) {
                            val m = msgsJson.getJSONObject(i)
                            val roleStr = m.optString("role", "USER")
                            val role = if (roleStr == "MODEL") MessageRole.MODEL else MessageRole.USER
                            add(
                                ChatMessage(
                                    id = m.optString("id", "m_$i"),
                                    role = role,
                                    text = m.optString("text", "")
                                )
                            )
                        }
                    }
                }
                Result.success(
                    BridgeConversationDetail(
                        id = root.optString("id", conversationId),
                        title = root.optString("title", "Conversación Mac"),
                        runState = root.optString("runState", "RUN_STATE_IDLE"),
                        messages = messages
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(RuntimeException("Error al leer conversación: ${e.localizedMessage}"))
        }
    }

    suspend fun createConversation(
        baseUrl: String,
        token: String,
        title: String,
        prompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val url = "${normalizeBaseUrl(baseUrl)}/conversations"
        val payload = JSONObject()
            .put("title", title)
            .put("prompt", prompt)
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${token.trim()}")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(RuntimeException(parseError(body, resp.code)))
                }
                val id = JSONObject(body).optString("id", "")
                if (id.isBlank()) {
                    Result.failure(RuntimeException("La Mac no devolvió un ID de conversación."))
                } else {
                    Result.success(id)
                }
            }
        } catch (e: Exception) {
            Result.failure(RuntimeException("Error al enviar a la Mac: ${e.localizedMessage}"))
        }
    }

    suspend fun listProjects(baseUrl: String, token: String): Result<List<BridgeFileEntry>> =
        fetchEntries("${normalizeBaseUrl(baseUrl)}/projects", token)

    suspend fun listDirectory(
        baseUrl: String,
        token: String,
        dirPath: String
    ): Result<List<BridgeFileEntry>> {
        val encoded = URLEncoder.encode(dirPath, "UTF-8")
        return fetchEntries("${normalizeBaseUrl(baseUrl)}/files?path=$encoded", token)
    }

    suspend fun readFileContent(
        baseUrl: String,
        token: String,
        filePath: String
    ): Result<AttachedFile> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(filePath, "UTF-8")
        val url = "${normalizeBaseUrl(baseUrl)}/files?path=$encoded"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer ${token.trim()}")
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(RuntimeException(parseError(body, resp.code)))
                }
                val root = JSONObject(body)
                Result.success(
                    AttachedFile(
                        name = root.optString("name", "archivo"),
                        content = root.optString("content", "")
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(RuntimeException("Error leyendo archivo: ${e.localizedMessage}"))
        }
    }

    private suspend fun fetchEntries(url: String, token: String): Result<List<BridgeFileEntry>> =
        withContext(Dispatchers.IO) {
            if (token.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Falta el Token del Puente Mac."))
            }
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${token.trim()}")
                .get()
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(RuntimeException(parseError(body, resp.code)))
                    }
                    val array = JSONObject(body).optJSONArray("entries")
                    val list = buildList {
                        if (array != null) {
                            for (i in 0 until array.length()) {
                                val o = array.getJSONObject(i)
                                add(
                                    BridgeFileEntry(
                                        name = o.optString("name"),
                                        path = o.optString("path"),
                                        isDir = o.optBoolean("isDir", false),
                                        size = o.optLong("size", 0L)
                                    )
                                )
                            }
                        }
                    }
                    Result.success(list)
                }
            } catch (e: Exception) {
                Result.failure(RuntimeException("Error explorando Mac: ${e.localizedMessage}"))
            }
        }

    private fun parseError(body: String, code: Int): String {
        return try {
            val msg = JSONObject(body).optString("error", "")
            if (msg.isNotBlank()) msg else "Error HTTP $code del puente Mac."
        } catch (_: Exception) {
            "Error HTTP $code del puente Mac."
        }
    }
}
