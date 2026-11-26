package org.librepad.browser

import org.junit.Assert.assertTrue
import org.junit.Test
import org.librepad.browser.ai.GeminiBridgeFormatter
import org.librepad.browser.ai.PageContextSnapshot
import org.librepad.browser.ai.QuickAiAction

class GeminiBridgeFormatterTest {

    @Test
    fun `formats structured Page-to-Gemini prompt with title selection and content`() {
        val snapshot = PageContextSnapshot(
            title = "Arquitetura LibreWolf e Privacidade Moderna",
            url = "https://librewolf.net/docs/settings/",
            selection = "Total Cookie Protection isola cookies entre sites diferentes.",
            headings = listOf("H1: Configurações de Privacidade", "H2: DNS-over-HTTPS"),
            content = "O navegador LibreWolf remove telemetria e aplica isolamento rigoroso de rastreadores.",
            wordCount = 140
        )

        val prompt = GeminiBridgeFormatter.buildGeminiWebPrompt(
            instruction = QuickAiAction.EXPLAIN_SELECTION.instruction,
            context = snapshot
        )

        assertTrue(prompt.contains("Título: Arquitetura LibreWolf e Privacidade Moderna"))
        assertTrue(prompt.contains("URL: https://librewolf.net/docs/settings/"))
        assertTrue(prompt.contains("Total Cookie Protection isola cookies entre sites diferentes."))
        assertTrue(prompt.contains("H2: DNS-over-HTTPS"))
    }

    @Test
    fun `offline extractive summarizer extracts meaningful Portuguese bullet points`() {
        val snapshot = PageContextSnapshot(
            title = "Navegação em Tablets com Gecko e IA",
            url = "https://example.org/tablet-browser",
            content = "Os tablets modernos exigem interfaces em tela dividida para produtividade real. " +
                "O motor Mozilla Gecko permite instalar extensões completas como uBlock Origin no Android. " +
                "Além disso, a integração híbrida com o Google Gemini permite resumir artigos longos sem sair da aba atual. " +
                "O uso de DNS-over-HTTPS protege todas as consultas de domínio contra interceptação na rede local.",
            headings = listOf("H1: Produtividade em Tablets", "H2: Extensões e IA"),
            wordCount = 68
        )

        val summary = GeminiBridgeFormatter.buildOfflineExtractiveSummary(
            userPrompt = "Resuma esta página",
            context = snapshot
        )

        assertTrue(summary.contains("Resumo Local Offline"))
        assertTrue(summary.contains("Navegação em Tablets com Gecko e IA"))
        assertTrue(summary.contains("uBlock Origin") || summary.contains("Google Gemini"))
    }
}
