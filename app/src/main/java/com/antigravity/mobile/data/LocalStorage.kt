package com.antigravity.mobile.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persistencia local segura usando SharedPreferences + Android Keystore
 * para secretos y archivo JSON interno para el historial de conversaciones.
 */
class LocalStorage(context: Context) {

    private val prefs = context.getSharedPreferences("antigravity_prefs", Context.MODE_PRIVATE)
    private val sessionsFile = File(context.filesDir, "sessions.json")

    fun loadSettings(): AppSettings {
        val providerName = prefs.getString("llm_provider", LlmProvider.GEMINI.name)
            ?: LlmProvider.GEMINI.name
        val provider = runCatching { LlmProvider.valueOf(providerName) }
            .getOrDefault(LlmProvider.GEMINI)

        val keysMap = mutableMapOf<LlmProvider, String>()
        LlmProvider.entries.forEach { p ->
            val enc = prefs.getString("api_key_enc_${p.name}", null)
            if (!enc.isNullOrBlank()) {
                keysMap[p] = CryptoHelper.decrypt(enc)
            }
        }

        // Migración transparente desde versiones anteriores (clave Gemini única)
        if (keysMap[LlmProvider.GEMINI].isNullOrBlank()) {
            val legacyEnc = prefs.getString("api_key_enc", null)
            val legacyPlain = prefs.getString("api_key", "") ?: ""
            val recovered = when {
                !legacyEnc.isNullOrBlank() -> CryptoHelper.decrypt(legacyEnc)
                legacyPlain.isNotBlank() -> legacyPlain
                else -> ""
            }
            if (recovered.isNotBlank()) {
                keysMap[LlmProvider.GEMINI] = recovered
                prefs.edit()
                    .putString("api_key_enc_${LlmProvider.GEMINI.name}", CryptoHelper.encrypt(recovered))
                    .remove("api_key_enc")
                    .remove("api_key")
                    .apply()
            }
        }

        val modeName = prefs.getString("expert_mode", ExpertMode.GENERAL.name) ?: ExpertMode.GENERAL.name
        val expertMode = runCatching { ExpertMode.valueOf(modeName) }.getOrDefault(ExpertMode.GENERAL)

        val savedModel = prefs.getString("model_id", provider.defaultModel) ?: provider.defaultModel
        val migratedModel = if (provider == LlmProvider.GEMINI &&
            (savedModel == "gemini-2.5-pro" || savedModel == "gemini-2.0-flash")
        ) {
            prefs.edit().putString("model_id", LlmProvider.GEMINI.defaultModel).apply()
            LlmProvider.GEMINI.defaultModel
        } else {
            savedModel
        }

        val appModeName = prefs.getString("app_mode", AppMode.DIRECTO_GEMINI.name)
            ?: AppMode.DIRECTO_GEMINI.name
        val appMode = runCatching { AppMode.valueOf(appModeName) }
            .getOrDefault(AppMode.DIRECTO_GEMINI)

        val bridgeTokenEnc = prefs.getString("bridge_token_enc", "") ?: ""
        val bridgeToken = if (bridgeTokenEnc.isNotBlank()) {
            CryptoHelper.decrypt(bridgeTokenEnc)
        } else {
            ""
        }

        return AppSettings(
            provider = provider,
            apiKeys = keysMap,
            modelId = migratedModel,
            customBaseUrl = prefs.getString("custom_base_url", LlmProvider.OPENAI_COMPATIBLE.defaultBaseUrl)
                ?: LlmProvider.OPENAI_COMPATIBLE.defaultBaseUrl,
            expertMode = expertMode,
            customSystemPrompt = prefs.getString("custom_prompt", "") ?: "",
            appMode = appMode,
            bridgeUrl = prefs.getString("bridge_url", "") ?: "",
            bridgeToken = bridgeToken
        )
    }

    fun saveSettings(settings: AppSettings) {
        val editor = prefs.edit()
            .putString("llm_provider", settings.provider.name)
            .putString("model_id", settings.modelId.trim().ifBlank { settings.provider.defaultModel })
            .putString("custom_base_url", settings.customBaseUrl.trim())
            .putString("expert_mode", settings.expertMode.name)
            .putString("custom_prompt", settings.customSystemPrompt.trim())
            .putString("app_mode", settings.appMode.name)
            .putString("bridge_url", settings.bridgeUrl.trim().trimEnd('/'))
            .putString("bridge_token_enc", CryptoHelper.encrypt(settings.bridgeToken.trim()))

        LlmProvider.entries.forEach { p ->
            val key = settings.apiKeys[p].orEmpty().trim()
            if (key.isNotBlank()) {
                editor.putString("api_key_enc_${p.name}", CryptoHelper.encrypt(key))
            } else {
                editor.remove("api_key_enc_${p.name}")
            }
        }
        editor.apply()
    }

    fun loadSessions(): List<ChatSession> {
        if (!sessionsFile.exists()) return emptyList()
        return try {
            val raw = sessionsFile.readText()
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val msgsJson = obj.optJSONArray("messages") ?: JSONArray()
                    val messages = buildList {
                        for (j in 0 until msgsJson.length()) {
                            val m = msgsJson.getJSONObject(j)
                            val roleStr = m.optString("role", "USER")
                            val role = runCatching { MessageRole.valueOf(roleStr) }
                                .getOrDefault(MessageRole.USER)
                            val img = if (m.has("imageBase64") && !m.isNull("imageBase64")) {
                                m.getString("imageBase64")
                            } else {
                                null
                            }
                            add(
                                ChatMessage(
                                    id = m.optString("id"),
                                    role = role,
                                    text = m.optString("text"),
                                    imageBase64 = img,
                                    timestamp = m.optLong("timestamp")
                                )
                            )
                        }
                    }
                    add(
                        ChatSession(
                            id = obj.optString("id"),
                            title = obj.optString("title", "Conversación"),
                            updatedAt = obj.optLong("updatedAt"),
                            isPinned = obj.optBoolean("isPinned", false),
                            messages = messages
                        )
                    )
                }
            }.sortedWith(compareByDescending<ChatSession> { it.isPinned }.thenByDescending { it.updatedAt })
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSessions(sessions: List<ChatSession>) {
        val array = JSONArray()
        for (session in sessions) {
            val sObj = JSONObject()
            sObj.put("id", session.id)
            sObj.put("title", session.title)
            sObj.put("updatedAt", session.updatedAt)
            sObj.put("isPinned", session.isPinned)

            val msgsArray = JSONArray()
            for (msg in session.messages) {
                val mObj = JSONObject()
                mObj.put("id", msg.id)
                mObj.put("role", msg.role.name)
                mObj.put("text", msg.text)
                if (msg.imageBase64 != null) {
                    mObj.put("imageBase64", msg.imageBase64)
                }
                mObj.put("timestamp", msg.timestamp)
                msgsArray.put(mObj)
            }
            sObj.put("messages", msgsArray)
            array.put(sObj)
        }
        sessionsFile.writeText(array.toString())
    }
}
