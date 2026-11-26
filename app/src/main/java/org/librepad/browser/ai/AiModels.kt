package org.librepad.browser.ai

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

enum class SplitPanelMode(val title: String) {
    GEMINI_WEB("Gemini Web (Conta Google)"),
    CONTEXTUAL_ASSISTANT("Assistente IA da Página")
}

enum class AiBackendProvider(
    val title: String,
    val subtitle: String,
    val defaultEndpoint: String,
    val defaultModel: String
) {
    GEMINI_API(
        title = "Google Gemini API",
        subtitle = "Nuvem rápida (gemini-2.5-flash / pro) com leitura completa da aba",
        defaultEndpoint = "https://generativelanguage.googleapis.com",
        defaultModel = "gemini-2.5-flash"
    ),
    OLLAMA_LOCAL(
        title = "Ollama (IA Local / LAN)",
        subtitle = "100% privado estilo LibreWolf (Termux localhost ou PC na rede)",
        defaultEndpoint = "http://127.0.0.1:11434",
        defaultModel = "gemma3:4b"
    ),
    OPENAI_COMPAT(
        title = "OpenAI-Compatível / llama.cpp",
        subtitle = "LM Studio, vLLM, OpenRouter ou servidor próprio",
        defaultEndpoint = "http://127.0.0.1:8080/v1",
        defaultModel = "local-model"
    ),
    OFFLINE_EXTRACTIVE(
        title = "Extrator Local Offline",
        subtitle = "Resumo estatístico instantâneo no próprio tablet, zero rede",
        defaultEndpoint = "",
        defaultModel = "librepad-extractive-v1"
    )
}

enum class QuickAiAction(val label: String, val instruction: String) {
    SUMMARIZE(
        label = "Resumir Aba",
        instruction = "Faça um resumo claro, estruturado e objetivo em português do conteúdo desta página, destacando a ideia central e as conclusões."
    ),
    KEY_POINTS(
        label = "Pontos-Chave",
        instruction = "Extraia os principais tópicos, dados técnicos, números e argumentos importantes desta página em formato de lista (bullet points)."
    ),
    EXPLAIN_SELECTION(
        label = "Explicar Seleção",
        instruction = "Explique de forma didática e detalhada em português o trecho selecionado na página, contextualizando-o com o restante do artigo."
    ),
    TRANSLATE_PT(
        label = "Traduzir PT-BR",
        instruction = "Traduza fielmente para o português do Brasil o trecho selecionado (ou os pontos principais da página, caso nada esteja selecionado), mantendo termos técnicos claros."
    ),
    CRITICAL_ANALYSIS(
        label = "Análise Crítica",
        instruction = "Analise criticamente o conteúdo desta página: identifique premissas, possíveis vieses, pontos fortes e o que merece verificação adicional."
    )
}

data class PageContextSnapshot(
    val title: String = "",
    val url: String = "",
    val description: String = "",
    val selection: String = "",
    val headings: List<String> = emptyList(),
    val content: String = "",
    val wordCount: Int = 0,
    val lang: String = "pt-BR"
) {
    val hasMeaningfulContent: Boolean
        get() = content.isNotBlank() || selection.isNotBlank() || description.isNotBlank()
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val providerBadge: String = "",
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AiSettingsState(
    val preferredSplitMode: SplitPanelMode = SplitPanelMode.GEMINI_WEB,
    val backendProvider: AiBackendProvider = AiBackendProvider.GEMINI_API,
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-2.5-flash",
    val ollamaEndpoint: String = "http://127.0.0.1:11434",
    val ollamaModel: String = "gemma3:4b",
    val openAiEndpoint: String = "http://127.0.0.1:8080/v1",
    val openAiApiKey: String = "",
    val openAiModel: String = "local-model",
    val autoSubmitGeminiWeb: Boolean = true,
    val includePageContextAutomatically: Boolean = true,
    val splitRatio: Float = 0.40f // 40% AI sidebar / 60% main web viewport on tablets
)

class AiPreferencesRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("librepad_ai_prefs", Context.MODE_PRIVATE)

    fun load(): AiSettingsState {
        val modeName = prefs.getString("split_mode", SplitPanelMode.GEMINI_WEB.name)
            ?: SplitPanelMode.GEMINI_WEB.name
        val providerName = prefs.getString("backend_provider", AiBackendProvider.GEMINI_API.name)
            ?: AiBackendProvider.GEMINI_API.name

        return AiSettingsState(
            preferredSplitMode = runCatching { SplitPanelMode.valueOf(modeName) }
                .getOrDefault(SplitPanelMode.GEMINI_WEB),
            backendProvider = runCatching { AiBackendProvider.valueOf(providerName) }
                .getOrDefault(AiBackendProvider.GEMINI_API),
            geminiApiKey = prefs.getString("gemini_api_key", "") ?: "",
            geminiModel = prefs.getString("gemini_model", "gemini-2.5-flash") ?: "gemini-2.5-flash",
            ollamaEndpoint = prefs.getString("ollama_endpoint", "http://127.0.0.1:11434")
                ?: "http://127.0.0.1:11434",
            ollamaModel = prefs.getString("ollama_model", "gemma3:4b") ?: "gemma3:4b",
            openAiEndpoint = prefs.getString("openai_endpoint", "http://127.0.0.1:8080/v1")
                ?: "http://127.0.0.1:8080/v1",
            openAiApiKey = prefs.getString("openai_api_key", "") ?: "",
            openAiModel = prefs.getString("openai_model", "local-model") ?: "local-model",
            autoSubmitGeminiWeb = prefs.getBoolean("auto_submit_gemini_web", true),
            includePageContextAutomatically = prefs.getBoolean("include_page_context", true),
            splitRatio = prefs.getFloat("split_ratio", 0.40f).coerceIn(0.28f, 0.62f)
        )
    }

    fun save(state: AiSettingsState) {
        prefs.edit()
            .putString("split_mode", state.preferredSplitMode.name)
            .putString("backend_provider", state.backendProvider.name)
            .putString("gemini_api_key", state.geminiApiKey.trim())
            .putString("gemini_model", state.geminiModel.trim().ifBlank { "gemini-2.5-flash" })
            .putString("ollama_endpoint", state.ollamaEndpoint.trim())
            .putString("ollama_model", state.ollamaModel.trim().ifBlank { "gemma3:4b" })
            .putString("openai_endpoint", state.openAiEndpoint.trim())
            .putString("openai_api_key", state.openAiApiKey.trim())
            .putString("openai_model", state.openAiModel.trim().ifBlank { "local-model" })
            .putBoolean("auto_submit_gemini_web", state.autoSubmitGeminiWeb)
            .putBoolean("include_page_context", state.includePageContextAutomatically)
            .putFloat("split_ratio", state.splitRatio.coerceIn(0.28f, 0.62f))
            .apply()
    }
}
