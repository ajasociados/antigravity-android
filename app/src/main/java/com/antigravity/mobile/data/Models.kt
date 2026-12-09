package com.antigravity.mobile.data

import java.util.UUID

enum class MessageRole {
    USER,
    MODEL
}

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val imageBase64: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class AttachedFile(
    val name: String,
    val content: String
)

data class ChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val updatedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val messages: List<ChatMessage> = emptyList()
)

data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val description: String
)

enum class LlmProvider(
    val label: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val suggestedModels: List<GeminiModelOption>
) {
    GEMINI(
        label = "Google Gemini",
        defaultModel = "gemini-3.8-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        suggestedModels = listOf(
            GeminiModelOption("gemini-3.8-flash", "Gemini 3.8 Flash", "Rápido y actual"),
            GeminiModelOption("gemini-3.8-pro", "Gemini 3.8 Pro", "Análisis profundo"),
            GeminiModelOption("gemini-2.5-flash", "Gemini 2.5 Flash", "Generación anterior")
        )
    ),
    OPENAI(
        label = "OpenAI (GPT)",
        defaultModel = "gpt-4o",
        defaultBaseUrl = "https://api.openai.com/v1",
        suggestedModels = listOf(
            GeminiModelOption("gpt-4o", "GPT-4o", "Multimodal rápido y preciso"),
            GeminiModelOption("gpt-4o-mini", "GPT-4o mini", "Económico y veloz"),
            GeminiModelOption("o3-mini", "o3-mini", "Razonamiento en código")
        )
    ),
    ANTHROPIC(
        label = "Anthropic (Claude)",
        defaultModel = "claude-sonnet-4-20250514",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        suggestedModels = listOf(
            GeminiModelOption("claude-sonnet-4-20250514", "Claude Sonnet 4", "Excelente en código y debugging"),
            GeminiModelOption("claude-3-7-sonnet-latest", "Claude 3.7 Sonnet", "Rápido y detallado"),
            GeminiModelOption("claude-3-5-haiku-latest", "Claude 3.5 Haiku", "Respuestas instantáneas")
        )
    ),
    OPENAI_COMPATIBLE(
        label = "OpenRouter / Custom",
        defaultModel = "google/gemini-2.5-flash",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        suggestedModels = listOf(
            GeminiModelOption("google/gemini-2.5-flash", "Gemini vía OpenRouter", "Multimodelo en OpenRouter"),
            GeminiModelOption("anthropic/claude-sonnet-4", "Claude Sonnet 4 (OR)", "Vía OpenRouter"),
            GeminiModelOption("deepseek/deepseek-chat", "DeepSeek Chat", "Vía OpenRouter")
        )
    )
}

object GeminiModels {
    val options: List<GeminiModelOption> = LlmProvider.GEMINI.suggestedModels
}

enum class ExpertMode(
    val label: String,
    val instruction: String
) {
    GENERAL(
        label = "General",
        instruction = "Asistente técnico versátil para programación, arquitectura y resolución de problemas."
    ),
    ANDROID_KOTLIN(
        label = "Android / Kotlin",
        instruction = "Especialista en Android nativo, Kotlin, Jetpack Compose, corrutinas, ciclo de vida y Gradle."
    ),
    AUTOMOTIVE_OBD(
        label = "Carro / OBD2",
        instruction = "Especialista en diagnóstico automotriz, protocolos OBD2/CAN-Bus, PIDs, Android Auto y apps para vehículos."
    ),
    DEBUG_EXPRESS(
        label = "Debug Exprés",
        instruction = "Responde ultra breve: 1 línea con la causa exacta del fallo y el bloque de código corregido sin explicación larga."
    )
}

enum class AppMode(val label: String) {
    DIRECTO_GEMINI("Directo (IA)"),
    MAC_BRIDGE("Tu Mac (Antigravity)")
}

data class AppSettings(
    val provider: LlmProvider = LlmProvider.GEMINI,
    val apiKeys: Map<LlmProvider, String> = emptyMap(),
    val modelId: String = LlmProvider.GEMINI.defaultModel,
    val customBaseUrl: String = LlmProvider.OPENAI_COMPATIBLE.defaultBaseUrl,
    val expertMode: ExpertMode = ExpertMode.GENERAL,
    val customSystemPrompt: String = "",
    val appMode: AppMode = AppMode.DIRECTO_GEMINI,
    val bridgeUrl: String = "",
    val bridgeToken: String = ""
) {
    val activeApiKey: String
        get() = apiKeys[provider].orEmpty()
}
