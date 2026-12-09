package com.antigravity.mobile

import com.antigravity.mobile.data.AppSettings
import com.antigravity.mobile.data.ExpertMode
import com.antigravity.mobile.data.GeminiModels
import com.antigravity.mobile.data.LlmProvider
import com.antigravity.mobile.ui.components.SyntaxHighlighter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelsAndSettingsTest {

    @Test
    fun defaultSettingsUseFastFlashModelAndGeneralMode() {
        val settings = AppSettings()
        assertEquals(LlmProvider.GEMINI, settings.provider)
        assertEquals("gemini-3.8-flash", settings.modelId)
        assertEquals(ExpertMode.GENERAL, settings.expertMode)
        assertTrue(GeminiModels.options.any { it.id == settings.modelId })
    }

    @Test
    fun allProvidersHaveDefaultModelAndSuggestions() {
        LlmProvider.entries.forEach { provider ->
            assertTrue(provider.label.isNotBlank())
            assertTrue(provider.defaultModel.isNotBlank())
            assertTrue(provider.defaultBaseUrl.isNotBlank())
            assertTrue(provider.suggestedModels.isNotEmpty())
        }
    }

    @Test
    fun activeApiKeyResolvesPerProvider() {
        val settings = AppSettings(
            provider = LlmProvider.ANTHROPIC,
            apiKeys = mapOf(
                LlmProvider.GEMINI to "g-key",
                LlmProvider.ANTHROPIC to "a-key"
            )
        )
        assertEquals("a-key", settings.activeApiKey)
    }

    @Test
    fun allExpertModesHaveNonEmptyInstructions() {
        ExpertMode.entries.forEach { mode ->
            assertTrue(mode.label.isNotBlank())
            assertTrue(mode.instruction.isNotBlank())
        }
    }

    @Test
    fun syntaxHighlighterPreservesTextEvenWithUnterminatedTokens() {
        val sample = "fun test() {\n  val s = \"sin cerrar\n  /* comentario\n  return 42\n}"
        val highlighted = SyntaxHighlighter.highlight(sample)
        assertEquals(sample, highlighted.text)
        assertTrue(highlighted.spanStyles.isNotEmpty())
    }
}
