package org.librepad.browser.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.librepad.browser.ai.PageContextSnapshot
import org.librepad.browser.privacy.BrowserUrlResolver
import org.librepad.browser.privacy.LibreWolfConfigGenerator
import org.librepad.browser.privacy.LibreWolfPrivacyState
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import org.mozilla.geckoview.WebRequestError
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class LibrePadEngine(
    private val appContext: Context,
    initialPrivacy: LibreWolfPrivacyState
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val onboardingPrefs =
        appContext.getSharedPreferences("librepad_onboarding", Context.MODE_PRIVATE)

    @Volatile
    private var privacyState: LibreWolfPrivacyState = initialPrivacy

    val runtime: GeckoRuntime by lazy { createConfiguredRuntime(initialPrivacy) }

    // Main Browser Tabs
    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    // Dedicated Gemini Split-View Session (shares persistent Google login cookies with standard tabs)
    private val _geminiUrl = MutableStateFlow(BrowserUrlResolver.GEMINI_WEB_URI)
    val geminiUrl: StateFlow<String> = _geminiUrl.asStateFlow()

    private val _geminiLoading = MutableStateFlow(false)
    val geminiLoading: StateFlow<Boolean> = _geminiLoading.asStateFlow()

    val geminiSession: GeckoSession by lazy { createDedicatedGeminiSession() }

    // WebExtensions State
    private val _extensions = MutableStateFlow<List<InstalledExtensionUi>>(emptyList())
    val extensions: StateFlow<List<InstalledExtensionUi>> = _extensions.asStateFlow()

    private val _isInstallingExtension = MutableStateFlow(false)
    val isInstallingExtension: StateFlow<Boolean> = _isInstallingExtension.asStateFlow()

    private val _pendingExtensionPrompt = MutableStateFlow<PendingExtensionPrompt?>(null)
    val pendingExtensionPrompt: StateFlow<PendingExtensionPrompt?> = _pendingExtensionPrompt.asStateFlow()

    private val _activeExtensionPopup = MutableStateFlow<ExtensionPopupSession?>(null)
    val activeExtensionPopup: StateFlow<ExtensionPopupSession?> = _activeExtensionPopup.asStateFlow()

    // Web Dialog Prompts (<select>, alert, confirm, prompt)
    private val _webDialogPrompt = MutableStateFlow<WebDialogPrompt?>(null)
    val webDialogPrompt: StateFlow<WebDialogPrompt?> = _webDialogPrompt.asStateFlow()

    // Toast / Snackbar Feedback Events
    private val _statusEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val statusEvents: SharedFlow<String> = _statusEvents.asSharedFlow()

    // DuckDuckGo AI Overview Search Events
    data class DuckDuckGoSearchEvent(
        val tabId: String,
        val query: String,
        val snippets: List<Pair<String, String>>
    )

    private val _ddgSearchEvents = MutableSharedFlow<DuckDuckGoSearchEvent>(extraBufferCapacity = 8)
    val ddgSearchEvents: SharedFlow<DuckDuckGoSearchEvent> = _ddgSearchEvents.asSharedFlow()

    private val _capturedGoogleTokenEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val capturedGoogleTokenEvents: SharedFlow<String> = _capturedGoogleTokenEvents.asSharedFlow()

    // External Activity Hooks (File Picker for Gemini uploads & Runtime Android Permissions)
    var filePickerLauncher: ((mimeTypes: Array<String>, multiple: Boolean, callback: (Array<Uri>?) -> Unit) -> Unit)? = null
    var androidPermissionLauncher: ((permissions: Array<String>, callback: (Boolean) -> Unit) -> Unit)? = null

    // Native Bridge Ports per Tab & Gemini Session
    private var builtInBridgeExtension: WebExtension? = null
    private val tabBridgePorts = ConcurrentHashMap<String, WebExtension.Port>()
    @Volatile
    private var geminiBridgePort: WebExtension.Port? = null
    private val extensionActions = ConcurrentHashMap<String, WebExtension.Action>()
    private val extensionIcons = ConcurrentHashMap<String, Bitmap>()

    @Volatile
    private var isInitialized = false

    fun warmUpRuntime() {
        // Trigger lazy GeckoRuntime initialization on the main thread during Application.onCreate
        val ignored = runtime
    }

    fun ensureInitialized(initialIntentUrl: String? = null) {
        if (isInitialized) {
            if (!initialIntentUrl.isNullOrBlank()) {
                createTab(initialUrl = initialIntentUrl, selectTab = true)
            }
            return
        }
        isInitialized = true

        // Initialize GeckoRuntime & WebExtensionController delegates
        setupExtensionController()

        // Warm up Gemini Web Split-View session in background so login/chat is instant on tablet split
        geminiSession.open(runtime)
        geminiSession.loadUri(BrowserUrlResolver.GEMINI_WEB_URI)

        // Open initial tab
        val startUrl = initialIntentUrl?.takeIf { it.isNotBlank() } ?: BrowserUrlResolver.HOME_URI
        createTab(initialUrl = startUrl, isPrivate = false, selectTab = true)

        // Ensure built-in AI Page Bridge + pre-installed uBlock Origin (LibreWolf default)
        installBuiltInBridgeAndOnboardUblock()
    }

    private fun createConfiguredRuntime(state: LibreWolfPrivacyState): GeckoRuntime {
        val configFile = LibreWolfConfigGenerator.writeConfigFile(appContext.filesDir, state)

        val cbSettings = buildContentBlockingSettings(state)
        val httpsMode = if (state.httpsOnlyMode) {
            GeckoRuntimeSettings.HTTPS_ONLY
        } else {
            GeckoRuntimeSettings.ALLOW_ALL
        }

        val runtimeSettings = GeckoRuntimeSettings.Builder()
            .configFilePath(configFile.absolutePath)
            .javaScriptEnabled(true)
            .extensionsProcessEnabled(true)
            .extensionsWebAPIEnabled(true)
            .aboutConfigEnabled(true)
            .fissionEnabled(true)
            .globalPrivacyControlEnabled(state.globalPrivacyControl)
            .allowInsecureConnections(httpsMode)
            .trustedRecursiveResolverMode(state.dohMode.geckoTrrMode)
            .trustedRecursiveResolverUri(state.effectiveDohUri)
            .contentBlocking(cbSettings)
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .doubleTapZoomingEnabled(true)
            .forceUserScalableEnabled(true)
            .consoleOutput(false)
            .build()

        val createdRuntime = GeckoRuntime.create(appContext, runtimeSettings)
        awaitGeckoThreadHandlerReady()
        return createdRuntime
    }

    /**
     * Workaround for upstream GeckoView race condition (`GeckoRuntime.java:191`):
     * `GeckoRuntime.init()` spawns `GeckoThread` asynchronously and immediately registers
     * `LifecycleListener` on `ProcessLifecycleOwner`. On fast ARM64 devices, `onResume()` can
     * fire before `GeckoThread.run()` assigns the non-volatile `ThreadUtils.sGeckoHandler`.
     * Waiting ~1-3ms and synchronizing on `sGeckoThread` establishes a JMM happens-before edge.
     */
    private fun awaitGeckoThreadHandlerReady() {
        val deadlineNs = System.nanoTime() + 3_000_000_000L // 3s safety cap (typically < 3ms)
        while (System.nanoTime() < deadlineNs) {
            val geckoThread = org.mozilla.gecko.util.ThreadUtils.sGeckoThread
            if (geckoThread != null) {
                synchronized(geckoThread) {
                    if (org.mozilla.gecko.util.ThreadUtils.sGeckoHandler != null) {
                        return
                    }
                }
            } else if (org.mozilla.gecko.util.ThreadUtils.sGeckoHandler != null) {
                return
            }
            try {
                Thread.sleep(2)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return
            }
        }
    }

    private fun buildContentBlockingSettings(state: LibreWolfPrivacyState): ContentBlocking.Settings {
        val bannerMode = if (state.rejectCookieBanners) {
            ContentBlocking.CookieBannerMode.COOKIE_BANNER_MODE_REJECT_OR_ACCEPT
        } else {
            ContentBlocking.CookieBannerMode.COOKIE_BANNER_MODE_DISABLED
        }

        return ContentBlocking.Settings.Builder()
            .antiTracking(ContentBlocking.AntiTracking.STRICT)
            // Total Cookie Protection (dFPI): isolates 3rd-party tracking cookies while keeping
            // Google Account & Gemini sessions persistent and functional!
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .cookieBehaviorPrivateMode(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .cookieBannerHandlingMode(bannerMode)
            .cookieBannerHandlingModePrivateBrowsing(ContentBlocking.CookieBannerMode.COOKIE_BANNER_MODE_REJECT)
            .queryParameterStrippingEnabled(state.stripTrackingParams)
            .queryParameterStrippingPrivateBrowsingEnabled(true)
            // LibreWolf disables remote Google SafeBrowsing telemetry by default (uBlock Origin handles malware domains locally)
            .safeBrowsing(ContentBlocking.SafeBrowsing.NONE)
            .build()
    }

    fun applyPrivacySettings(newState: LibreWolfPrivacyState) {
        privacyState = newState
        LibreWolfConfigGenerator.writeConfigFile(appContext.filesDir, newState)

        // Apply live runtime settings immediately (GPC & deep about:config prefs also persist in YAML config)
        val rtSettings = runtime.settings
        rtSettings.setAllowInsecureConnections(
            if (newState.httpsOnlyMode) GeckoRuntimeSettings.HTTPS_ONLY else GeckoRuntimeSettings.ALLOW_ALL
        )
        rtSettings.setTrustedRecursiveResolverMode(newState.dohMode.geckoTrrMode)
        rtSettings.setTrustedRecursiveResolverUri(newState.effectiveDohUri)

        emitStatus("Escudo LibreWolf atualizado (DoH & Proteções ativas)")
    }

    // =========================================================================
    // Tab & Session Management
    // =========================================================================

    fun createTab(
        initialUrl: String = BrowserUrlResolver.HOME_URI,
        isPrivate: Boolean = false,
        selectTab: Boolean = true,
        parentTabId: String? = null,
        openImmediately: Boolean = true
    ): BrowserTab {
        val desktopDefault = privacyState.defaultDesktopModeOnTablets
        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(isPrivate)
            .useTrackingProtection(true)
            .allowJavascript(true)
            .userAgentMode(
                if (desktopDefault) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            .viewportMode(
                if (desktopDefault) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            )
            .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
            .build()

        val session = GeckoSession(sessionSettings)
        val newTab = BrowserTab(
            session = session,
            url = initialUrl,
            title = if (isPrivate) "Aba Privada" else "Nova Aba",
            isPrivate = isPrivate,
            isDesktopMode = desktopDefault,
            parentTabId = parentTabId,
            isPopupChild = parentTabId != null
        )

        attachTabDelegates(newTab.id, session)
        builtInBridgeExtension?.let { ext ->
            attachSessionBridgeDelegate(ext, session, tabId = newTab.id, isGeminiSplit = false)
        }
        // Attach action delegates for already loaded extensions
        _extensions.value.forEach { extUi ->
            if (!extUi.isBuiltInBridge) {
                attachExtensionActionToSession(extUi.rawExtension, session)
            }
        }

        if (openImmediately) {
            session.open(runtime)
        }

        _tabs.update { current -> current + newTab }
        if (selectTab || _activeTabId.value == null) {
            selectTab(newTab.id)
        }

        if (openImmediately && !newTab.isHomePage) {
            val resolved = BrowserUrlResolver.resolveInput(
                initialUrl,
                privacyState.searchEngine,
                privacyState.stripTrackingParams
            )
            session.loadUri(resolved)
        }

        return newTab
    }

    fun selectTab(tabId: String) {
        val target = _tabs.value.find { it.id == tabId } ?: return
        val previousId = _activeTabId.value
        if (previousId != null && previousId != tabId) {
            _tabs.value.find { it.id == previousId }?.let { prev ->
                runCatching { runtime.webExtensionController.setTabActive(prev.session, false) }
            }
        }
        _activeTabId.value = tabId
        runCatching { runtime.webExtensionController.setTabActive(target.session, true) }
    }

    fun closeTab(tabId: String) {
        val currentList = _tabs.value
        val index = currentList.indexOfFirst { it.id == tabId }
        if (index == -1) return

        val closingTab = currentList[index]
        tabBridgePorts.remove(tabId)?.disconnect()
        runCatching { closingTab.session.close() }

        val remaining = currentList.filterNot { it.id == tabId }
        _tabs.value = remaining

        if (remaining.isEmpty()) {
            createTab(initialUrl = BrowserUrlResolver.HOME_URI, isPrivate = false, selectTab = true)
        } else if (_activeTabId.value == tabId) {
            val parent = closingTab.parentTabId?.let { pid -> remaining.find { it.id == pid } }
            val fallback = parent ?: remaining[index.coerceAtMost(remaining.lastIndex)]
            selectTab(fallback.id)
        }
    }

    fun loadInputInActiveTab(rawInput: String) {
        val active = getActiveTab() ?: createTab()
        val resolved = BrowserUrlResolver.resolveInput(
            rawInput = rawInput,
            searchEngine = privacyState.searchEngine,
            stripTracking = privacyState.stripTrackingParams
        )

        if (BrowserUrlResolver.isXpiAddonUrl(resolved)) {
            installExtensionFromUrl(resolved)
            return
        }

        updateTab(active.id) {
            it.copy(
                url = resolved,
                title = if (resolved == BrowserUrlResolver.HOME_URI) "Início LibrePad" else it.title
            )
        }

        if (resolved != BrowserUrlResolver.HOME_URI) {
            active.session.loadUri(resolved)
        }
    }

    fun reloadActiveTab() {
        val active = getActiveTab() ?: return
        if (!active.isHomePage) {
            active.session.reload()
        }
    }

    fun stopActiveTab() {
        getActiveTab()?.session?.stop()
    }

    fun goBackActiveTab() {
        val active = getActiveTab() ?: return
        if (active.canGoBack) {
            active.session.goBack()
        }
    }

    fun goForwardActiveTab() {
        val active = getActiveTab() ?: return
        if (active.canGoForward) {
            active.session.goForward()
        }
    }

    fun toggleDesktopModeForActiveTab() {
        val active = getActiveTab() ?: return
        val nextDesktop = !active.isDesktopMode
        active.session.settings.userAgentMode = if (nextDesktop) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        active.session.settings.viewportMode = if (nextDesktop) {
            GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        }
        updateTab(active.id) { it.copy(isDesktopMode = nextDesktop) }
        if (!active.isHomePage) {
            active.session.reload()
        }
        emitStatus(if (nextDesktop) "Modo Desktop/Tablet ativado nesta aba" else "Modo Compacto/Mobile ativado nesta aba")
    }

    fun findInActiveTab(query: String, backwards: Boolean = false) {
        val active = getActiveTab() ?: return
        if (query.isBlank()) {
            active.session.finder.clear()
            return
        }
        active.session.finder.displayFlags = GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL
        val flags = if (backwards) GeckoSession.FINDER_FIND_BACKWARDS else GeckoSession.FINDER_FIND_FORWARD
        active.session.finder.find(query, flags)
    }

    fun clearFindInActiveTab() {
        getActiveTab()?.session?.finder?.clear()
    }

    fun getActiveTab(): BrowserTab? {
        val id = _activeTabId.value ?: return _tabs.value.firstOrNull()
        return _tabs.value.find { it.id == id }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.update { list ->
            list.map { tab -> if (tab.id == tabId) transform(tab) else tab }
        }
    }

    // =========================================================================
    // Dedicated Gemini Web Split-View & Page Bridge
    // =========================================================================

    private fun createDedicatedGeminiSession(): GeckoSession {
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .useTrackingProtection(true)
            .allowJavascript(true)
            // Desktop UA gives tablet users the full desktop-grade Gemini experience + clean Google SSO
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP)
            .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
            .build()

        val session = GeckoSession(settings)

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!url.isNullOrBlank()) {
                    _geminiUrl.value = url
                }
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                // Critical for "Sign in with Google" or external citations opened from Gemini Web!
                // Return an UNOPENED GeckoSession so Gecko preserves window.opener for OAuth completion.
                val childTab = createTab(
                    initialUrl = uri,
                    isPrivate = false,
                    selectTab = true,
                    parentTabId = _activeTabId.value,
                    openImmediately = false
                )
                return GeckoResult.fromValue(childTab.session)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                _geminiLoading.value = true
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                _geminiLoading.value = false
            }
        }

        session.promptDelegate = createSharedPromptDelegate()
        session.permissionDelegate = createSharedPermissionDelegate()

        return session
    }

    fun reloadGeminiSplitSession() {
        geminiSession.reload()
    }

    fun navigateGeminiSplitTo(url: String) {
        geminiSession.loadUri(url)
    }

    fun requestFreshPageContext() {
        val active = getActiveTab() ?: return
        val port = tabBridgePorts[active.id] ?: return
        runCatching {
            val req = JSONObject()
                .put("action", "EXTRACT_PAGE_CONTEXT")
                .put("requestId", System.currentTimeMillis().toString())
            port.postMessage(req)
        }
    }

    fun sendPromptToGeminiWebSplit(prompt: String, autoSubmit: Boolean) {
        // Always copy to clipboard as an instant 100% reliable fallback
        copyToClipboard("Prompt Gemini LibrePad", prompt)

        // Ensure Gemini session is on gemini.google.com
        val currentGeminiUrl = _geminiUrl.value
        if (!currentGeminiUrl.contains("gemini.google.com")) {
            geminiSession.loadUri(BrowserUrlResolver.GEMINI_WEB_URI)
        }

        val port = geminiBridgePort
        if (port != null) {
            runCatching {
                val msg = JSONObject()
                    .put("action", "INJECT_GEMINI_PROMPT")
                    .put("prompt", prompt)
                    .put("autoSubmit", autoSubmit)
                port.postMessage(msg)
            }.onFailure {
                emitStatus("Prompt copiado! Cole no campo do Gemini (Ctrl+V ou toque longo).")
            }
        } else {
            emitStatus("Prompt copiado! Faça login no Google Gemini ao lado e cole no chat.")
        }
    }

    private fun copyToClipboard(label: String, text: String) {
        runCatching {
            val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
        }
    }

    // =========================================================================
    // Tab Delegates (Navigation, Content, OAuth Popups, Prompts, Permissions)
    // =========================================================================

    private fun attachTabDelegates(tabId: String, session: GeckoSession) {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val safeUrl = url ?: return
                val isDdgSearch = safeUrl.contains("duckduckgo.com") && safeUrl.contains("q=")
                updateTab(tabId) { tab ->
                    tab.copy(
                        url = safeUrl,
                        pageContext = if (tab.pageContext.url != safeUrl) {
                            PageContextSnapshot(url = safeUrl, title = tab.title)
                        } else {
                            tab.pageContext
                        },
                        ddgAiOverview = if (isDdgSearch) tab.ddgAiOverview else null
                    )
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                updateTab(tabId) { it.copy(canGoBack = canGoBack) }
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                updateTab(tabId) { it.copy(canGoForward = canGoForward) }
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val uri = request.uri
                // Intercept direct .xpi add-on links (e.g. from addons.mozilla.org or GitHub releases)
                if (BrowserUrlResolver.isXpiAddonUrl(uri)) {
                    installExtensionFromUrl(uri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }

                // Strip ad/tracking query params on top-level navigations while keeping OAuth intact
                if (privacyState.stripTrackingParams &&
                    !request.isRedirect &&
                    (uri.startsWith("https://") || uri.startsWith("http://"))
                ) {
                    val cleaned = BrowserUrlResolver.stripTrackingParameters(uri)
                    if (cleaned != uri) {
                        mainHandler.post { session.loadUri(cleaned) }
                        return GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                }

                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                // Essential for Google Sign-In / OAuth popups (accounts.google.com) and target="_blank"
                val parent = _tabs.value.find { it.id == tabId }
                val childTab = createTab(
                    initialUrl = uri.ifBlank { "about:blank" },
                    isPrivate = parent?.isPrivate ?: false,
                    selectTab = true,
                    parentTabId = tabId,
                    openImmediately = false // GeckoView opens returned session internally!
                )
                return GeckoResult.fromValue(childTab.session)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                val safeUri = uri ?: "URL desconhecida"
                val html = """
                    <!DOCTYPE html>
                    <html lang="pt-BR">
                    <head>
                      <meta charset="utf-8"/>
                      <meta name="viewport" content="width=device-width,initial-scale=1"/>
                      <style>
                        body { background:#0B1320; color:#E2E8F0; font-family:sans-serif; display:flex; align-items:center; justify-content:center; min-height:90vh; margin:0; padding:24px; }
                        .card { max-width:540px; background:#132033; border:1px solid #1E3A5F; border-radius:18px; padding:28px; }
                        h2 { color:#38BDF8; margin-top:0; }
                        code { color:#94A3B8; word-break:break-all; }
                        button { margin-top:18px; background:#0284C7; color:white; border:none; border-radius:10px; padding:10px 20px; font-size:15px; cursor:pointer; }
                      </style>
                    </head>
                    <body>
                      <div class="card">
                        <h2>Não foi possível carregar esta página</h2>
                        <p>O motor Gecko/LibreWolf interrompeu ou não encontrou resposta segura para:</p>
                        <code>$safeUri</code>
                        <p style="font-size:13px;color:#94A3B8;margin-top:14px;">Código Gecko: ${error.code} (Categoria ${error.category}). Verifique sua conexão ou as configurações de HTTPS-Only / DNS-over-HTTPS no Escudo LibreWolf.</p>
                        <button onclick="location.reload()">Tentar novamente</button>
                      </div>
                    </body>
                    </html>
                """.trimIndent()
                return GeckoResult.fromValue("data:text/html;charset=utf-8," + Uri.encode(html))
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    updateTab(tabId) {
                        it.copy(
                            title = title,
                            pageContext = it.pageContext.copy(title = title)
                        )
                    }
                }
            }

            override fun onCloseRequest(session: GeckoSession) {
                // Triggered when an OAuth login popup finishes and calls window.close()!
                mainHandler.post { closeTab(tabId) }
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                updateTab(tabId) {
                    it.copy(isLoading = true, progress = 12, blockedTrackersCount = 0)
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                updateTab(tabId) { it.copy(progress = progress) }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                updateTab(tabId) { it.copy(isLoading = false, progress = 100) }
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                updateTab(tabId) {
                    it.copy(
                        isSecure = securityInfo.isSecure || it.isHomePage || it.url.startsWith("about:"),
                        securityHost = securityInfo.host ?: ""
                    )
                }
            }
        }

        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(
                session: GeckoSession,
                event: ContentBlocking.BlockEvent
            ) {
                updateTab(tabId) { it.copy(blockedTrackersCount = it.blockedTrackersCount + 1) }
            }
        }

        session.promptDelegate = createSharedPromptDelegate()
        session.permissionDelegate = createSharedPermissionDelegate()
    }

    private fun createSharedPromptDelegate(): GeckoSession.PromptDelegate {
        return object : GeckoSession.PromptDelegate {
            override fun onPopupPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.PopupPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val target = prompt.targetUri.orEmpty()
                val isOAuthOrTrusted = target.contains("accounts.google.com") ||
                    target.contains("google.com") ||
                    target.contains("oauth") ||
                    target.contains("auth")
                val decision = if (isOAuthOrTrusted) AllowOrDeny.ALLOW else AllowOrDeny.ALLOW
                return GeckoResult.fromValue(prompt.confirm(decision))
            }

            override fun onAlertPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.AlertPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                _webDialogPrompt.value = WebDialogPrompt.Alert(
                    title = prompt.title ?: "Aviso da Página",
                    message = prompt.message ?: "",
                    onDismiss = {
                        _webDialogPrompt.value = null
                        result.complete(prompt.dismiss())
                    }
                )
                return result
            }

            override fun onButtonPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ButtonPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                _webDialogPrompt.value = WebDialogPrompt.Confirm(
                    title = prompt.title ?: "Confirmação",
                    message = prompt.message ?: "",
                    onResult = { confirmed ->
                        _webDialogPrompt.value = null
                        if (confirmed) {
                            result.complete(
                                prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE)
                            )
                        } else {
                            result.complete(
                                prompt.confirm(GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE)
                            )
                        }
                    }
                )
                return result
            }

            override fun onTextPrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.TextPrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                _webDialogPrompt.value = WebDialogPrompt.TextInput(
                    title = prompt.title ?: "Entrada de Texto",
                    message = prompt.message ?: "",
                    defaultValue = prompt.defaultValue ?: "",
                    onResult = { value ->
                        _webDialogPrompt.value = null
                        if (value != null) {
                            result.complete(prompt.confirm(value))
                        } else {
                            result.complete(prompt.dismiss())
                        }
                    }
                )
                return result
            }

            override fun onChoicePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.ChoicePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                val flatChoices = mutableListOf<WebDialogPrompt.ChoiceOption>()
                prompt.choices.forEach { ch ->
                    val subItems = ch.items
                    if (subItems != null && subItems.isNotEmpty()) {
                        subItems.forEach { sub ->
                            if (!sub.separator) {
                                flatChoices.add(
                                    WebDialogPrompt.ChoiceOption(
                                        id = sub.id,
                                        label = "${ch.label} — ${sub.label}",
                                        selected = sub.selected,
                                        disabled = sub.disabled
                                    )
                                )
                            }
                        }
                    } else if (!ch.separator) {
                        flatChoices.add(
                            WebDialogPrompt.ChoiceOption(
                                id = ch.id,
                                label = ch.label,
                                selected = ch.selected,
                                disabled = ch.disabled
                            )
                        )
                    }
                }
                val isMulti = prompt.type == GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE
                _webDialogPrompt.value = WebDialogPrompt.ChoiceSelect(
                    title = prompt.title?.takeIf { it.isNotBlank() } ?: "Selecionar Opção",
                    choices = flatChoices,
                    isMultiple = isMulti,
                    onSelectIds = { ids ->
                        _webDialogPrompt.value = null
                        if (ids == null) {
                            result.complete(prompt.dismiss())
                        } else if (isMulti) {
                            result.complete(prompt.confirm(ids))
                        } else {
                            val single = ids.firstOrNull()
                            if (single != null) result.complete(prompt.confirm(single))
                            else result.complete(prompt.dismiss())
                        }
                    }
                )
                return result
            }

            override fun onFilePrompt(
                session: GeckoSession,
                prompt: GeckoSession.PromptDelegate.FilePrompt
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val result = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                val launcher = filePickerLauncher
                if (launcher == null) {
                    result.complete(prompt.dismiss())
                    return result
                }
                val mimes = prompt.mimeTypes?.takeIf { it.isNotEmpty() } ?: arrayOf("*/*")
                val multiple = prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE
                launcher.invoke(mimes, multiple) { uris ->
                    if (uris.isNullOrEmpty()) {
                        result.complete(prompt.dismiss())
                    } else if (multiple) {
                        result.complete(prompt.confirm(appContext, uris))
                    } else {
                        result.complete(prompt.confirm(appContext, uris.first()))
                    }
                }
                return result
            }
        }
    }

    private fun createSharedPermissionDelegate(): GeckoSession.PermissionDelegate {
        return object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val perms = permissions?.map { it }?.toTypedArray()
                val launcher = androidPermissionLauncher
                if (perms.isNullOrEmpty() || launcher == null) {
                    callback.reject()
                    return
                }
                launcher.invoke(perms) { granted ->
                    if (granted) callback.grant() else callback.reject()
                }
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                // Allow storage access & persistent storage for Google / Gemini; deny tracking permissions
                val response = when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_TRACKING ->
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                    GeckoSession.PermissionDelegate.PERMISSION_PERSISTENT_STORAGE,
                    GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS,
                    GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS ->
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                    else ->
                        GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                }
                return GeckoResult.fromValue(response)
            }
        }
    }

    // =========================================================================
    // WebExtensions Controller, Built-in Bridge & Pre-installed uBlock Origin
    // =========================================================================

    private fun setupExtensionController() {
        val controller = runtime.webExtensionController

        controller.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                // Auto-grant pre-bundled uBlock Origin during initial LibreWolf onboarding
                if (extension.id == CuratedExtensionCatalog.UBLOCK_ORIGIN_ID &&
                    !onboardingPrefs.getBoolean("ublock_onboarded", false)
                ) {
                    onboardingPrefs.edit().putBoolean("ublock_onboarded", true).apply()
                    return GeckoResult.fromValue(
                        WebExtension.PermissionPromptResponse(true, true)
                    )
                }

                val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                val meta = extension.metaData
                _pendingExtensionPrompt.value = PendingExtensionPrompt(
                    extensionName = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id,
                    extensionId = extension.id,
                    version = meta?.version ?: "",
                    permissions = permissions.toList(),
                    origins = origins.toList(),
                    onDecision = { allowInstall, allowPrivate ->
                        _pendingExtensionPrompt.value = null
                        result.complete(
                            WebExtension.PermissionPromptResponse(allowInstall, allowPrivate)
                        )
                    }
                )
                return result
            }

            override fun onUpdatePrompt(
                currentlyInstalled: WebExtension,
                updatedExtension: WebExtension,
                newPermissions: Array<out String>,
                newOrigins: Array<out String>
            ): GeckoResult<AllowOrDeny> {
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }
        }

        controller.setAddonManagerDelegate(object : WebExtensionController.AddonManagerDelegate {
            override fun onInstalled(extension: WebExtension) {
                registerExtensionDelegates(extension)
                refreshExtensionsList()
                val name = extension.metaData?.name ?: extension.id
                emitStatus("Extensão instalada: $name")
            }

            override fun onEnabled(extension: WebExtension) {
                refreshExtensionsList()
            }

            override fun onDisabled(extension: WebExtension) {
                refreshExtensionsList()
            }

            override fun onUninstalled(extension: WebExtension) {
                extensionActions.remove(extension.id)
                extensionIcons.remove(extension.id)
                refreshExtensionsList()
            }

            override fun onReady(extension: WebExtension) {
                registerExtensionDelegates(extension)
                refreshExtensionsList()
            }
        })
    }

    private fun installBuiltInBridgeAndOnboardUblock() {
        val controller = runtime.webExtensionController

        // 1. Ensure Built-in AI & Gemini Bridge WebExtension
        controller.ensureBuiltIn(
            "resource://android/assets/extensions/librepad_bridge/",
            CuratedExtensionCatalog.INTERNAL_BRIDGE_ID
        ).accept(
            { bridgeExt ->
                if (bridgeExt != null) {
                    builtInBridgeExtension = bridgeExt
                    // Attach to existing tabs and Gemini Split-View session
                    _tabs.value.forEach { tab ->
                        attachSessionBridgeDelegate(bridgeExt, tab.session, tab.id, isGeminiSplit = false)
                    }
                    attachSessionBridgeDelegate(bridgeExt, geminiSession, "gemini_split", isGeminiSplit = true)
                }
                refreshExtensionsListAndCheckUblock()
            },
            {
                refreshExtensionsListAndCheckUblock()
            }
        )
    }

    private fun refreshExtensionsListAndCheckUblock() {
        runtime.webExtensionController.list().accept { list ->
            val safeList = list ?: emptyList()
            safeList.forEach { registerExtensionDelegates(it) }
            publishExtensionsUi(safeList)

            val hasUblock = safeList.any { it.id == CuratedExtensionCatalog.UBLOCK_ORIGIN_ID }
            val alreadyOnboarded = onboardingPrefs.getBoolean("ublock_onboarded", false)
            if (!hasUblock && !alreadyOnboarded) {
                installBundledUblockOrigin(silentOnboarding = true)
            }
        }
    }

    fun installBundledUblockOrigin(silentOnboarding: Boolean = false) {
        engineScope.launch(Dispatchers.IO) {
            runCatching {
                _isInstallingExtension.value = true
                val targetFile = File(appContext.cacheDir, "ublock_origin_bundled.xpi")
                appContext.assets.open("extensions/ublock_origin.xpi").use { input ->
                    targetFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                val fileUri = Uri.fromFile(targetFile).toString()
                mainHandler.post {
                    runtime.webExtensionController.install(
                        fileUri,
                        if (silentOnboarding) {
                            WebExtensionController.INSTALLATION_METHOD_ONBOARDING
                        } else {
                            WebExtensionController.INSTALLATION_METHOD_MANAGER
                        }
                    ).accept(
                        { ext ->
                            _isInstallingExtension.value = false
                            onboardingPrefs.edit().putBoolean("ublock_onboarded", true).apply()
                            if (ext != null) {
                                registerExtensionDelegates(ext)
                                // Also allow uBlock Origin in private tabs by default (LibreWolf standard)
                                runtime.webExtensionController.setAllowedInPrivateBrowsing(ext, true)
                                    .accept { refreshExtensionsList() }
                            }
                            refreshExtensionsList()
                        },
                        { err ->
                            _isInstallingExtension.value = false
                            if (!silentOnboarding) {
                                emitStatus("Falha ao instalar uBlock Origin: ${err?.message ?: "erro desconhecido"}")
                            }
                        }
                    )
                }
            }.onFailure { err ->
                _isInstallingExtension.value = false
                if (!silentOnboarding) {
                    emitStatus("Erro ao extrair uBlock Origin local: ${err.message}")
                }
            }
        }
    }

    fun installExtensionFromUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        _isInstallingExtension.value = true
        emitStatus("Baixando e verificando extensão…")

        runtime.webExtensionController.install(
            trimmed,
            WebExtensionController.INSTALLATION_METHOD_MANAGER
        ).accept(
            { ext ->
                _isInstallingExtension.value = false
                if (ext != null) {
                    registerExtensionDelegates(ext)
                    refreshExtensionsList()
                }
            },
            { err ->
                _isInstallingExtension.value = false
                emitStatus("Não foi possível instalar extensão: ${err?.message ?: "verifique o link .xpi"}")
            }
        )
    }

    fun installExtensionFromContentUri(contentUri: Uri) {
        engineScope.launch(Dispatchers.IO) {
            runCatching {
                _isInstallingExtension.value = true
                val tempXpi = File(appContext.cacheDir, "local_addon_${System.currentTimeMillis()}.xpi")
                appContext.contentResolver.openInputStream(contentUri)?.use { input ->
                    tempXpi.outputStream().use { out -> input.copyTo(out) }
                } ?: throw IllegalStateException("Não foi possível ler o arquivo .xpi selecionado.")

                val fileUri = Uri.fromFile(tempXpi).toString()
                mainHandler.post {
                    runtime.webExtensionController.install(
                        fileUri,
                        WebExtensionController.INSTALLATION_METHOD_FROM_FILE
                    ).accept(
                        { ext ->
                            _isInstallingExtension.value = false
                            if (ext != null) {
                                registerExtensionDelegates(ext)
                                refreshExtensionsList()
                            }
                        },
                        { err ->
                            _isInstallingExtension.value = false
                            emitStatus("Falha ao instalar .xpi: ${err?.message ?: "assinatura ou manifesto inválido"}")
                        }
                    )
                }
            }.onFailure { err ->
                _isInstallingExtension.value = false
                emitStatus("Erro no arquivo .xpi: ${err.message}")
            }
        }
    }

    fun setExtensionEnabled(extUi: InstalledExtensionUi, enabled: Boolean) {
        val controller = runtime.webExtensionController
        val call = if (enabled) {
            controller.enable(extUi.rawExtension, WebExtensionController.EnableSource.USER)
        } else {
            controller.disable(extUi.rawExtension, WebExtensionController.EnableSource.USER)
        }
        call.accept({ refreshExtensionsList() }, { refreshExtensionsList() })
    }

    fun setExtensionPrivateAllowed(extUi: InstalledExtensionUi, allowed: Boolean) {
        runtime.webExtensionController
            .setAllowedInPrivateBrowsing(extUi.rawExtension, allowed)
            .accept({ refreshExtensionsList() }, { refreshExtensionsList() })
    }

    fun uninstallExtension(extUi: InstalledExtensionUi) {
        if (extUi.isBuiltInBridge) return
        runtime.webExtensionController.uninstall(extUi.rawExtension).accept(
            {
                extensionActions.remove(extUi.id)
                extensionIcons.remove(extUi.id)
                refreshExtensionsList()
                emitStatus("Extensão removida: ${extUi.name}")
            },
            { err ->
                emitStatus("Erro ao remover extensão: ${err?.message ?: ""}")
            }
        )
    }

    fun triggerExtensionActionOrOptions(extUi: InstalledExtensionUi) {
        val action = extUi.browserAction ?: extensionActions[extUi.id]
        if (action != null) {
            action.click()
        } else if (!extUi.optionsPageUrl.isNullOrBlank()) {
            createTab(initialUrl = extUi.optionsPageUrl, selectTab = true)
        } else {
            emitStatus("Esta extensão atua automaticamente em segundo plano.")
        }
    }

    fun openExtensionOptionsInTab(extUi: InstalledExtensionUi) {
        val opts = extUi.optionsPageUrl
        if (!opts.isNullOrBlank()) {
            dismissExtensionPopup()
            createTab(initialUrl = opts, selectTab = true)
        } else {
            triggerExtensionActionOrOptions(extUi)
        }
    }

    fun dismissExtensionPopup() {
        val current = _activeExtensionPopup.value ?: return
        _activeExtensionPopup.value = null
        runCatching { current.session.close() }
    }

    fun refreshExtensionsList() {
        runtime.webExtensionController.list().accept(
            { list ->
                val safe = list ?: emptyList()
                safe.forEach { registerExtensionDelegates(it) }
                publishExtensionsUi(safe)
            },
            { /* ignore transient list error */ }
        )
    }

    private fun publishExtensionsUi(rawList: List<WebExtension>) {
        // Load icons asynchronously if not cached yet
        rawList.forEach { ext ->
            if (!extensionIcons.containsKey(ext.id)) {
                ext.metaData?.icon?.getBitmap(64)?.accept(
                    { bmp ->
                        if (bmp != null) {
                            extensionIcons[ext.id] = bmp
                            _extensions.update { current ->
                                current.map { item ->
                                    if (item.id == ext.id) item.copy(iconBitmap = bmp) else item
                                }
                            }
                        }
                    },
                    { /* ignore icon decode failure */ }
                )
            }
        }

        val mapped = rawList
            .filter { it.id != CuratedExtensionCatalog.INTERNAL_BRIDGE_ID }
            .map { ext ->
                val meta = ext.metaData
                val action = extensionActions[ext.id]
                InstalledExtensionUi(
                    id = ext.id,
                    name = meta?.name?.takeIf { it.isNotBlank() } ?: ext.id,
                    version = meta?.version ?: "1.0",
                    description = meta?.description ?: "",
                    enabled = meta?.enabled ?: true,
                    allowedInPrivateBrowsing = meta?.allowedInPrivateBrowsing ?: false,
                    optionsPageUrl = meta?.optionsPageUrl?.takeIf { it.isNotBlank() },
                    isBuiltInBridge = ext.id == CuratedExtensionCatalog.INTERNAL_BRIDGE_ID,
                    badgeText = action?.badgeText?.trim().orEmpty(),
                    iconBitmap = extensionIcons[ext.id],
                    rawExtension = ext,
                    browserAction = action
                )
            }
            .sortedBy { if (it.id == CuratedExtensionCatalog.UBLOCK_ORIGIN_ID) "0" else it.name.lowercase() }

        _extensions.value = mapped
    }

    private fun registerExtensionDelegates(extension: WebExtension) {
        if (extension.id == CuratedExtensionCatalog.INTERNAL_BRIDGE_ID) {
            builtInBridgeExtension = extension
            extension.setMessageDelegate(
                object : WebExtension.MessageDelegate {
                    override fun onConnect(port: WebExtension.Port) {
                        // Background bridge connected
                    }
                },
                "librepad_bridge_bg"
            )
            return
        }

        val actionDelegate = createExtensionActionDelegate(extension)
        extension.setActionDelegate(actionDelegate)
        _tabs.value.forEach { tab ->
            attachExtensionActionToSession(extension, tab.session)
        }

        extension.tabDelegate = object : WebExtension.TabDelegate {
            override fun onNewTab(
                source: WebExtension,
                createDetails: WebExtension.CreateTabDetails
            ): GeckoResult<GeckoSession> {
                dismissExtensionPopup()
                val targetUrl = createDetails.url?.takeIf { it.isNotBlank() } ?: "about:blank"
                val newTab = createTab(
                    initialUrl = targetUrl,
                    isPrivate = false,
                    selectTab = createDetails.active ?: true,
                    openImmediately = false // GeckoView opens WebExtension-created tabs internally
                )
                return GeckoResult.fromValue(newTab.session)
            }

            override fun onOpenOptionsPage(source: WebExtension) {
                val optsUrl = source.metaData?.optionsPageUrl
                if (!optsUrl.isNullOrBlank()) {
                    dismissExtensionPopup()
                    createTab(initialUrl = optsUrl, selectTab = true)
                }
            }
        }
    }

    private fun attachExtensionActionToSession(extension: WebExtension, session: GeckoSession) {
        session.webExtensionController.setActionDelegate(
            extension,
            createExtensionActionDelegate(extension)
        )
    }

    private fun createExtensionActionDelegate(extension: WebExtension): WebExtension.ActionDelegate {
        return object : WebExtension.ActionDelegate {
            override fun onBrowserAction(
                ext: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action
            ) {
                val merged = extensionActions[ext.id]?.let { action.withDefault(it) } ?: action
                extensionActions[ext.id] = merged
                _extensions.update { list ->
                    list.map { item ->
                        if (item.id == ext.id) {
                            item.copy(
                                browserAction = merged,
                                badgeText = merged.badgeText?.trim().orEmpty()
                            )
                        } else item
                    }
                }
            }

            override fun onPageAction(
                ext: WebExtension,
                session: GeckoSession?,
                action: WebExtension.Action
            ) {
                onBrowserAction(ext, session, action)
            }

            override fun onTogglePopup(
                ext: WebExtension,
                action: WebExtension.Action
            ): GeckoResult<GeckoSession> {
                return createExtensionPopupGeckoSession(ext)
            }

            override fun onOpenPopup(
                ext: WebExtension,
                action: WebExtension.Action
            ): GeckoResult<GeckoSession> {
                return createExtensionPopupGeckoSession(ext)
            }
        }
    }

    private fun createExtensionPopupGeckoSession(ext: WebExtension): GeckoResult<GeckoSession> {
        dismissExtensionPopup()
        val popupSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(getActiveTab()?.isPrivate ?: false)
            .allowJavascript(true)
            .build()
        val popupSession = GeckoSession(popupSettings)
        popupSession.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) {
                mainHandler.post { dismissExtensionPopup() }
            }
        }
        popupSession.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                dismissExtensionPopup()
                val newTab = createTab(
                    initialUrl = uri,
                    selectTab = true,
                    openImmediately = false
                )
                return GeckoResult.fromValue(newTab.session)
            }
        }
        popupSession.promptDelegate = createSharedPromptDelegate()

        val displayName = ext.metaData?.name?.takeIf { it.isNotBlank() } ?: ext.id
        _activeExtensionPopup.value = ExtensionPopupSession(
            extensionName = displayName,
            session = popupSession
        )
        // Return UNOPENED popupSession; GeckoView opens it internally as an extension popup!
        return GeckoResult.fromValue(popupSession)
    }

    // =========================================================================
    // Built-in Session Bridge Port Handling (DOM Extraction & Gemini Injection)
    // =========================================================================

    private fun attachSessionBridgeDelegate(
        bridgeExtension: WebExtension,
        session: GeckoSession,
        tabId: String,
        isGeminiSplit: Boolean
    ) {
        session.webExtensionController.setMessageDelegate(
            bridgeExtension,
            object : WebExtension.MessageDelegate {
                override fun onConnect(port: WebExtension.Port) {
                    if (isGeminiSplit) {
                        geminiBridgePort = port
                    } else {
                        tabBridgePorts[tabId] = port
                    }

                    port.setDelegate(object : WebExtension.PortDelegate {
                        override fun onPortMessage(message: Any, port: WebExtension.Port) {
                            val json = message as? JSONObject ?: return
                            handleBridgePortJson(json, tabId, isGeminiSplit)
                        }

                        override fun onDisconnect(port: WebExtension.Port) {
                            if (isGeminiSplit) {
                                if (geminiBridgePort === port) geminiBridgePort = null
                            } else {
                                tabBridgePorts.remove(tabId, port)
                            }
                        }
                    })
                }
            },
            "librepad_bridge"
        )
    }

    private fun handleBridgePortJson(json: JSONObject, tabId: String, isGeminiSplit: Boolean) {
        when (json.optString("type")) {
            "PAGE_CONTEXT" -> {
                if (!isGeminiSplit) {
                    val headingsArr = json.optJSONArray("headings")
                    val headings = buildList {
                        if (headingsArr != null) {
                            for (i in 0 until headingsArr.length()) {
                                val h = headingsArr.optString(i)
                                if (h.isNotBlank()) add(h)
                            }
                        }
                    }
                    val snapshot = PageContextSnapshot(
                        title = json.optString("title"),
                        url = json.optString("url"),
                        description = json.optString("description"),
                        selection = json.optString("selection"),
                        headings = headings,
                        content = json.optString("content"),
                        wordCount = json.optInt("wordCount", 0),
                        lang = json.optString("lang", "pt-BR")
                    )
                    updateTab(tabId) { it.copy(pageContext = snapshot) }
                }
            }

            "SELECTION_CHANGED" -> {
                if (!isGeminiSplit) {
                    val sel = json.optString("selection")
                    updateTab(tabId) {
                        it.copy(pageContext = it.pageContext.copy(selection = sel))
                    }
                }
            }

            "GEMINI_INJECT_RESULT" -> {
                val ok = json.optBoolean("ok", false)
                val submitted = json.optBoolean("submitted", false)
                if (ok) {
                    emitStatus(
                        if (submitted) "Contexto da aba enviado ao Gemini!"
                        else "Contexto inserido no campo do Gemini!"
                    )
                } else {
                    emitStatus("Prompt copiado! Faça login na conta Google no Gemini e cole (Ctrl+V).")
                }
            }

            "DDG_SEARCH_RESULTS" -> {
                if (!isGeminiSplit) {
                    val query = json.optString("query").trim()
                    val arr = json.optJSONArray("results")
                    if (query.isNotBlank() && arr != null && arr.length() > 0) {
                        val snippets = buildList {
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                val title = obj.optString("title").trim()
                                val snippet = obj.optString("snippet").trim()
                                if (title.isNotBlank() && snippet.isNotBlank()) {
                                    add(title to snippet)
                                }
                            }
                        }
                        if (snippets.isNotEmpty()) {
                            _ddgSearchEvents.tryEmit(
                                DuckDuckGoSearchEvent(
                                    tabId = tabId,
                                    query = query,
                                    snippets = snippets
                                )
                            )
                        }
                    }
                }
            }

            "GOOGLE_TOKEN_CAPTURED" -> {
                val token = json.optString("token").trim()
                if (token.startsWith("AIza") || token.startsWith("ya29.")) {
                    _capturedGoogleTokenEvents.tryEmit(token)
                    emitStatus("✅ Token do Google Gemini conectado automaticamente!")
                }
            }
        }
    }

    fun updateTabDdgAiOverview(
        tabId: String,
        transform: (DuckDuckGoAiOverview?) -> DuckDuckGoAiOverview?
    ) {
        updateTab(tabId) { tab ->
            tab.copy(ddgAiOverview = transform(tab.ddgAiOverview))
        }
    }

    private fun emitStatus(message: String) {
        _statusEvents.tryEmit(message)
    }
}
