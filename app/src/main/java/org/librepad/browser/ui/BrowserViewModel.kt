package org.librepad.browser.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.librepad.browser.LibrePadApp
import org.librepad.browser.ai.AiAssistantClient
import org.librepad.browser.ai.AiChatMessage
import org.librepad.browser.ai.AiSettingsState
import org.librepad.browser.ai.GeminiBridgeFormatter
import org.librepad.browser.ai.QuickAiAction
import org.librepad.browser.ai.SplitPanelMode
import org.librepad.browser.engine.DuckDuckGoAiOverview
import org.librepad.browser.engine.LibrePadEngine
import org.librepad.browser.privacy.LibreWolfPrivacyState
import org.librepad.browser.privacy.SearchEngine

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as LibrePadApp
    val engine: LibrePadEngine = app.engine
    private val privacyRepo = app.privacyRepository
    private val aiRepo = app.aiRepository
    private val aiClient = AiAssistantClient()

    private val _privacyState = MutableStateFlow(privacyRepo.load())
    val privacyState: StateFlow<LibreWolfPrivacyState> = _privacyState.asStateFlow()

    private val _aiSettings = MutableStateFlow(aiRepo.load())
    val aiSettings: StateFlow<AiSettingsState> = _aiSettings.asStateFlow()

    private val _isAiSidebarOpen = MutableStateFlow(false)
    val isAiSidebarOpen: StateFlow<Boolean> = _isAiSidebarOpen.asStateFlow()

    private val _chatMessages = MutableStateFlow(
        listOf(
            AiChatMessage(
                isUser = false,
                text = "Olá! Sou o assistente híbrido do **LibrePad**.\n\n" +
                    "• Use a guia **Gemini Web** acima para acessar `gemini.google.com` com sua Conta Google persistente e enviar páginas com 1 toque.\n" +
                    "• Ou use esta guia **Assistente da Página** com **Gemini API**, **Ollama (IA local)** ou **Resumo Offline**.",
                providerBadge = "LibrePad IA"
            )
        )
    )
    val chatMessages: StateFlow<List<AiChatMessage>> = _chatMessages.asStateFlow()

    private val _isAiGenerating = MutableStateFlow(false)
    val isAiGenerating: StateFlow<Boolean> = _isAiGenerating.asStateFlow()

    private val _showShieldSheet = MutableStateFlow(false)
    val showShieldSheet: StateFlow<Boolean> = _showShieldSheet.asStateFlow()

    private val _showExtensionsSheet = MutableStateFlow(false)
    val showExtensionsSheet: StateFlow<Boolean> = _showExtensionsSheet.asStateFlow()

    private val _showAiSettingsDialog = MutableStateFlow(false)
    val showAiSettingsDialog: StateFlow<Boolean> = _showAiSettingsDialog.asStateFlow()

    private val _showFindBar = MutableStateFlow(false)
    val showFindBar: StateFlow<Boolean> = _showFindBar.asStateFlow()

    private val _showTabSwitcherSheet = MutableStateFlow(false)
    val showTabSwitcherSheet: StateFlow<Boolean> = _showTabSwitcherSheet.asStateFlow()

    // LRU cache for DuckDuckGo AI summaries (0 extra tokens on repeated/back-forward searches)
    private val ddgSummaryCache = object : LinkedHashMap<String, Pair<String, String>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<String, String>>?): Boolean {
            return size > 30
        }
    }

    init {
        viewModelScope.launch {
            engine.ddgSearchEvents.collect { event ->
                if (_privacyState.value.duckDuckGoAiMode) {
                    summarizeDuckDuckGoSearch(event)
                }
            }
        }
        viewModelScope.launch {
            engine.capturedGoogleTokenEvents.collect { token ->
                updateAiSettings {
                    it.copy(
                        backendProvider = org.librepad.browser.ai.AiBackendProvider.GEMINI_API,
                        geminiApiKey = token
                    )
                }
            }
        }
    }

    private fun summarizeDuckDuckGoSearch(event: LibrePadEngine.DuckDuckGoSearchEvent) {
        val settings = _aiSettings.value
        val cacheKey = "${settings.backendProvider.name}:${event.query.lowercase().trim()}"
        val cached = ddgSummaryCache[cacheKey]
        if (cached != null) {
            engine.updateTabDdgAiOverview(event.tabId) {
                DuckDuckGoAiOverview(
                    query = event.query,
                    summary = cached.first,
                    providerBadge = "${cached.second} (Cache)",
                    isLoading = false
                )
            }
            return
        }

        engine.updateTabDdgAiOverview(event.tabId) {
            DuckDuckGoAiOverview(
                query = event.query,
                isLoading = true
            )
        }

        viewModelScope.launch {
            val result = aiClient.summarizeDuckDuckGoSearch(
                query = event.query,
                snippets = event.snippets,
                settings = settings
            )
            result.fold(
                onSuccess = { (summary, badge) ->
                    ddgSummaryCache[cacheKey] = summary to badge
                    engine.updateTabDdgAiOverview(event.tabId) {
                        DuckDuckGoAiOverview(
                            query = event.query,
                            summary = summary,
                            providerBadge = badge,
                            isLoading = false
                        )
                    }
                },
                onFailure = { err ->
                    engine.updateTabDdgAiOverview(event.tabId) {
                        DuckDuckGoAiOverview(
                            query = event.query,
                            summary = "Não foi possível resumir agora (${err.message ?: "erro de rede"}).",
                            providerBadge = "Erro",
                            isLoading = false
                        )
                    }
                }
            )
        }
    }

    fun toggleGoogleDuckDuckGoSwitch() {
        val current = _privacyState.value.searchEngine
        val next = if (current == SearchEngine.GOOGLE) SearchEngine.DUCKDUCKGO else SearchEngine.GOOGLE
        updatePrivacyState { it.copy(searchEngine = next) }
    }

    fun selectSearchEngine(engineChoice: SearchEngine) {
        updatePrivacyState { it.copy(searchEngine = engineChoice) }
    }

    fun toggleDuckDuckGoAiMode() {
        updatePrivacyState { it.copy(duckDuckGoAiMode = !it.duckDuckGoAiMode) }
    }

    fun toggleDdgOverviewCollapsed(tabId: String) {
        engine.updateTabDdgAiOverview(tabId) { cur ->
            cur?.copy(isCollapsed = !cur.isCollapsed)
        }
    }

    fun dismissDdgOverview(tabId: String) {
        engine.updateTabDdgAiOverview(tabId) { cur ->
            cur?.copy(isDismissed = true)
        }
    }

    fun toggleAiSidebar(forceOpen: Boolean? = null) {
        val next = forceOpen ?: !_isAiSidebarOpen.value
        _isAiSidebarOpen.value = next
        if (next) {
            engine.requestFreshPageContext()
        }
    }

    fun setSplitPanelMode(mode: SplitPanelMode) {
        val updated = _aiSettings.value.copy(preferredSplitMode = mode)
        _aiSettings.value = updated
        aiRepo.save(updated)
        engine.requestFreshPageContext()
    }

    fun updateSplitRatio(newRatio: Float) {
        val clamped = newRatio.coerceIn(0.28f, 0.62f)
        val updated = _aiSettings.value.copy(splitRatio = clamped)
        _aiSettings.value = updated
        aiRepo.save(updated)
    }

    fun updatePrivacyState(transform: (LibreWolfPrivacyState) -> LibreWolfPrivacyState) {
        val next = transform(_privacyState.value)
        _privacyState.value = next
        privacyRepo.save(next)
        engine.applyPrivacySettings(next)
    }

    fun updateAiSettings(transform: (AiSettingsState) -> AiSettingsState) {
        val next = transform(_aiSettings.value)
        _aiSettings.value = next
        aiRepo.save(next)
    }

    fun setShowShieldSheet(show: Boolean) {
        _showShieldSheet.value = show
    }

    fun setShowExtensionsSheet(show: Boolean) {
        if (show) engine.refreshExtensionsList()
        _showExtensionsSheet.value = show
    }

    fun setShowAiSettingsDialog(show: Boolean) {
        _showAiSettingsDialog.value = show
    }

    fun setShowFindBar(show: Boolean) {
        _showFindBar.value = show
        if (!show) engine.clearFindInActiveTab()
    }

    fun setShowTabSwitcherSheet(show: Boolean) {
        _showTabSwitcherSheet.value = show
    }

    /**
     * Extracts fresh readable context from the active tab and injects a structured prompt
     * directly into the official `gemini.google.com` Split-View session.
     */
    fun sendActivePageToGeminiWeb(action: QuickAiAction? = null, customInstruction: String? = null) {
        viewModelScope.launch {
            _isAiSidebarOpen.value = true
            setSplitPanelMode(SplitPanelMode.GEMINI_WEB)
            engine.requestFreshPageContext()
            delay(220) // Allow content script snapshot to arrive

            val activeTab = engine.getActiveTab()
            val instruction = customInstruction
                ?: action?.instruction
                ?: "Analise e resuma em português o conteúdo desta página aberta ao lado:"

            val formatted = GeminiBridgeFormatter.buildGeminiWebPrompt(
                instruction = instruction,
                context = activeTab?.pageContext
            )
            engine.sendPromptToGeminiWebSplit(
                prompt = formatted,
                autoSubmit = _aiSettings.value.autoSubmitGeminiWeb
            )
        }
    }

    /**
     * Runs a Quick AI Action or custom prompt in the native Contextual Assistant panel
     * (Google Gemini API, Local Ollama, OpenAI-compatible server, or Offline Extractive engine).
     */
    fun sendNativeAiPrompt(userText: String) {
        val trimmed = userText.trim()
        if (trimmed.isBlank() || _isAiGenerating.value) return

        viewModelScope.launch {
            _isAiSidebarOpen.value = true
            engine.requestFreshPageContext()
            delay(180)

            val historySnapshot = _chatMessages.value
            val userMsg = AiChatMessage(isUser = true, text = trimmed)
            _chatMessages.update { it + userMsg }
            _isAiGenerating.value = true

            val pageCtx = engine.getActiveTab()?.pageContext
            val result = aiClient.sendPrompt(
                userMessage = trimmed,
                history = historySnapshot,
                pageContext = pageCtx,
                settings = _aiSettings.value
            )

            _isAiGenerating.value = false
            result.fold(
                onSuccess = { (reply, badge) ->
                    _chatMessages.update {
                        it + AiChatMessage(
                            isUser = false,
                            text = reply,
                            providerBadge = badge
                        )
                    }
                },
                onFailure = { err ->
                    _chatMessages.update {
                        it + AiChatMessage(
                            isUser = false,
                            text = "Não foi possível concluir a solicitação de IA: ${err.message ?: "Erro de conexão"}.\n\n" +
                                "Verifique as configurações ⚙️ ou use a aba **Gemini Web (Conta Google)**.",
                            providerBadge = "Erro",
                            isError = true
                        )
                    }
                }
            )
        }
    }

    fun clearNativeChat() {
        _chatMessages.value = listOf(
            AiChatMessage(
                isUser = false,
                text = "Histórico limpo. Pronto para analisar a aba atual!",
                providerBadge = "LibrePad IA"
            )
        )
    }
}
