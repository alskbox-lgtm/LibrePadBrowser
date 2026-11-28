package org.librepad.browser.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.librepad.browser.ai.QuickAiAction
import org.librepad.browser.ai.SplitPanelMode
import org.librepad.browser.engine.WebDialogPrompt
import org.librepad.browser.privacy.BrowserUrlResolver
import org.librepad.browser.ui.components.AiSettingsDialog
import org.librepad.browser.ui.components.BrowserToolbar
import org.librepad.browser.ui.components.CompactTabSwitcherSheet
import org.librepad.browser.ui.components.ExtensionInstallPromptDialog
import org.librepad.browser.ui.components.ExtensionPopupDialog
import org.librepad.browser.ui.components.ExtensionsManagerSheet
import org.librepad.browser.ui.components.FindInPageBar
import org.librepad.browser.ui.components.GeckoWebViewport
import org.librepad.browser.ui.components.HybridAiSidebar
import org.librepad.browser.ui.components.LibreWolfShieldSheet
import org.librepad.browser.ui.components.StartPageOverlay
import org.librepad.browser.ui.components.TabletTabStrip
import org.librepad.browser.ui.theme.GeminiViolet
import org.librepad.browser.ui.theme.GeminiVioletContainer
import org.librepad.browser.ui.theme.WolfCyan
import org.librepad.browser.ui.theme.WolfNavyBg
import org.librepad.browser.ui.theme.WolfSurface
import org.librepad.browser.ui.theme.WolfSurfaceVariant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    omniboxFocusRequester: FocusRequester,
    onRequestPickLocalXpi: () -> Unit
) {
    val engine = viewModel.engine
    val tabs by engine.tabs.collectAsState()
    val activeTabId by engine.activeTabId.collectAsState()
    val activeTab = remember(tabs, activeTabId) {
        tabs.find { it.id == activeTabId } ?: tabs.firstOrNull()
    }

    val privacyState by viewModel.privacyState.collectAsState()
    val aiSettings by viewModel.aiSettings.collectAsState()
    val isAiSidebarOpen by viewModel.isAiSidebarOpen.collectAsState()
    val chatMessages by viewModel.chatMessages.collectAsState()
    val isAiGenerating by viewModel.isAiGenerating.collectAsState()

    val geminiUrl by engine.geminiUrl.collectAsState()
    val geminiLoading by engine.geminiLoading.collectAsState()

    val installedExtensions by engine.extensions.collectAsState()
    val isInstallingExtension by engine.isInstallingExtension.collectAsState()
    val pendingExtensionPrompt by engine.pendingExtensionPrompt.collectAsState()
    val activeExtensionPopup by engine.activeExtensionPopup.collectAsState()
    val webDialogPrompt by engine.webDialogPrompt.collectAsState()

    val showShieldSheet by viewModel.showShieldSheet.collectAsState()
    val showExtensionsSheet by viewModel.showExtensionsSheet.collectAsState()
    val showAiSettingsDialog by viewModel.showAiSettingsDialog.collectAsState()
    val showFindBar by viewModel.showFindBar.collectAsState()
    val showTabSwitcherSheet by viewModel.showTabSwitcherSheet.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(engine) {
        engine.statusEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Back gesture / hardware back button navigation
    BackHandler(enabled = activeTab?.canGoBack == true || isAiSidebarOpen) {
        when {
            activeTab?.canGoBack == true -> engine.goBackActiveTab()
            isAiSidebarOpen -> viewModel.toggleAiSidebar(false)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(WolfNavyBg)
            .systemBarsPadding()
            .imePadding()
    ) {
        val totalWidthDp = maxWidth
        // Native Tablet & Convertible Threshold (600dp+ renders desktop-style tab bar & side-by-side Split-View)
        val isTabletLayout = totalWidthDp >= 600.dp
        val isSplitCapable = totalWidthDp >= 680.dp
        val density = LocalDensity.current
        val totalWidthPx = with(density) { totalWidthDp.toPx().coerceAtLeast(1f) }

        Scaffold(
            containerColor = WolfNavyBg,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                // 1. Desktop-style Horizontal Tab Bar on Tablets
                if (isTabletLayout) {
                    TabletTabStrip(
                        tabs = tabs,
                        activeTabId = activeTab?.id,
                        onSelectTab = { engine.selectTab(it) },
                        onCloseTab = { engine.closeTab(it) },
                        onNewTab = { engine.createTab(isPrivate = false, selectTab = true) },
                        onNewPrivateTab = { engine.createTab(isPrivate = true, selectTab = true) }
                    )
                }

                // 2. Unified Omnibox, LibreWolf Shield, Extensions & Gemini Split-View Toolbar
                BrowserToolbar(
                    activeTab = activeTab,
                    tabCount = tabs.size,
                    isTabletLayout = isTabletLayout,
                    isAiSidebarOpen = isAiSidebarOpen,
                    searchEngine = privacyState.searchEngine,
                    duckDuckGoAiMode = privacyState.duckDuckGoAiMode,
                    enabledExtensions = installedExtensions.filter { it.enabled },
                    omniboxFocusRequester = omniboxFocusRequester,
                    onBack = { engine.goBackActiveTab() },
                    onForward = { engine.goForwardActiveTab() },
                    onReloadOrStop = {
                        if (activeTab?.isLoading == true) engine.stopActiveTab()
                        else engine.reloadActiveTab()
                    },
                    onSubmitUrl = { engine.loadInputInActiveTab(it) },
                    onToggleGoogleDdg = { viewModel.toggleGoogleDuckDuckGoSwitch() },
                    onToggleDdgAiMode = { viewModel.toggleDuckDuckGoAiMode() },
                    onOpenShield = { viewModel.setShowShieldSheet(true) },
                    onClickExtensionIcon = { engine.triggerExtensionActionOrOptions(it) },
                    onOpenExtensionsManager = { viewModel.setShowExtensionsSheet(true) },
                    onToggleDesktopMode = { engine.toggleDesktopModeForActiveTab() },
                    onToggleFindBar = { viewModel.setShowFindBar(!showFindBar) },
                    onToggleAiSidebar = { viewModel.toggleAiSidebar() },
                    onOpenCompactTabs = { viewModel.setShowTabSwitcherSheet(true) }
                )

                // 3. Optional Find-in-Page Bar
                AnimatedVisibility(visible = showFindBar) {
                    FindInPageBar(
                        onSearch = { q, back -> engine.findInActiveTab(q, back) },
                        onClose = { viewModel.setShowFindBar(false) }
                    )
                }

                // 4. Main Workspace: Resizable Tablet Split-View (Browser <-> Hybrid Gemini/AI)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    val sidebarRatio = aiSettings.splitRatio
                    val browserWeight = if (isSplitCapable && isAiSidebarOpen) {
                        (1f - sidebarRatio).coerceIn(0.35f, 0.72f)
                    } else {
                        1f
                    }

                    // Left / Primary Browser Pane
                    Box(
                        modifier = Modifier
                            .weight(browserWeight)
                            .fillMaxHeight()
                    ) {
                        if (activeTab != null) {
                            if (activeTab.isHomePage) {
                                StartPageOverlay(
                                    isPrivateTab = activeTab.isPrivate,
                                    privacyState = privacyState,
                                    installedExtensionsCount = installedExtensions.size,
                                    onNavigate = { engine.loadInputInActiveTab(it) },
                                    onSelectSearchEngine = { viewModel.selectSearchEngine(it) },
                                    onToggleDdgAiMode = { viewModel.toggleDuckDuckGoAiMode() },
                                    onOpenGeminiSplit = { viewModel.toggleAiSidebar(true) },
                                    onOpenExtensions = { viewModel.setShowExtensionsSheet(true) },
                                    onOpenShield = { viewModel.setShowShieldSheet(true) }
                                )
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    // Google-AI-Overview-style automatic summary card for DuckDuckGo searches
                                    val ddgOverview = activeTab.ddgAiOverview
                                    if (privacyState.duckDuckGoAiMode &&
                                        ddgOverview != null &&
                                        !ddgOverview.isDismissed
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(WolfSurface)
                                                .border(
                                                    1.dp,
                                                    GeminiViolet.copy(alpha = 0.55f),
                                                    RoundedCornerShape(14.dp)
                                                )
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = GeminiViolet,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(7.dp))
                                                Text(
                                                    text = "Modo IA • DuckDuckGo",
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = GeminiViolet
                                                )
                                                if (ddgOverview.providerBadge.isNotBlank()) {
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = ddgOverview.providerBadge,
                                                        fontSize = 10.5.sp,
                                                        color = WolfCyan,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(WolfNavyBg)
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Spacer(Modifier.weight(1f))
                                                if (!ddgOverview.isLoading && ddgOverview.summary.isNotBlank()) {
                                                    TextButton(
                                                        onClick = {
                                                            viewModel.sendActivePageToGeminiWeb(
                                                                customInstruction = "Aprofunde a resposta para a busca: \"${ddgOverview.query}\"\n\nResumo inicial:\n${ddgOverview.summary}"
                                                            )
                                                        }
                                                    ) {
                                                        Text("Aprofundar", fontSize = 11.sp, color = WolfCyan)
                                                    }
                                                }
                                                IconButton(
                                                    onClick = { viewModel.toggleDdgOverviewCollapsed(activeTab.id) },
                                                    modifier = Modifier.size(26.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (ddgOverview.isCollapsed) Icons.Default.KeyboardArrowDown
                                                        else Icons.Default.KeyboardArrowUp,
                                                        contentDescription = "Recolher/Expandir",
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { viewModel.dismissDdgOverview(activeTab.id) },
                                                    modifier = Modifier.size(26.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Fechar resumo",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }

                                            if (!ddgOverview.isCollapsed) {
                                                Spacer(Modifier.height(4.dp))
                                                if (ddgOverview.isLoading) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(vertical = 4.dp)
                                                    ) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(15.dp),
                                                            strokeWidth = 2.dp,
                                                            color = GeminiViolet
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(
                                                            text = "Sintetizando resultados de \"${ddgOverview.query}\" (modo econômico)…",
                                                            fontSize = 12.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .heightIn(max = 175.dp)
                                                            .verticalScroll(rememberScrollState())
                                                    ) {
                                                        Text(
                                                            text = ddgOverview.summary,
                                                            fontSize = 13.sp,
                                                            lineHeight = 18.sp,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    GeckoWebViewport(
                                        session = activeTab.session,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                    )
                                }
                            }

                            // Floating Stylus/Touch Selection Action Button when text is highlighted
                            val selectedText = activeTab.pageContext.selection
                            if (selectedText.isNotBlank() && !activeTab.isHomePage) {
                                ExtendedFloatingActionButton(
                                    onClick = {
                                        if (aiSettings.preferredSplitMode == SplitPanelMode.GEMINI_WEB) {
                                            viewModel.sendActivePageToGeminiWeb(QuickAiAction.EXPLAIN_SELECTION)
                                        } else {
                                            viewModel.toggleAiSidebar(true)
                                            viewModel.sendNativeAiPrompt(QuickAiAction.EXPLAIN_SELECTION.instruction)
                                        }
                                    },
                                    containerColor = GeminiVioletContainer,
                                    contentColor = GeminiViolet,
                                    icon = {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                                    },
                                    text = {
                                        Text(
                                            text = "Perguntar ao Gemini sobre seleção",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(16.dp)
                                )
                            }
                        }
                    }

                    // Draggable Split Divider + Right Hybrid AI Sidebar on Tablets
                    if (isSplitCapable && isAiSidebarOpen) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(10.dp)
                                .fillMaxHeight()
                                .background(WolfNavyBg)
                                .pointerInput(totalWidthPx) {
                                    detectHorizontalDragGestures { change, dragAmount ->
                                        change.consume()
                                        val deltaRatio = -dragAmount / totalWidthPx
                                        viewModel.updateSplitRatio(aiSettings.splitRatio + deltaRatio)
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(WolfCyan.copy(alpha = 0.55f))
                            )
                        }

                        HybridAiSidebar(
                            activeTab = activeTab,
                            geminiSession = engine.geminiSession,
                            geminiUrl = geminiUrl,
                            geminiLoading = geminiLoading,
                            aiSettings = aiSettings,
                            chatMessages = chatMessages,
                            isAiGenerating = isAiGenerating,
                            onSelectMode = { viewModel.setSplitPanelMode(it) },
                            onSendPageToGeminiWeb = { act, custom ->
                                viewModel.sendActivePageToGeminiWeb(act, custom)
                            },
                            onReloadGeminiWeb = { engine.reloadGeminiSplitSession() },
                            onNavigateGeminiWeb = { engine.navigateGeminiSplitTo(it) },
                            onOpenGeminiInFullTab = {
                                viewModel.toggleAiSidebar(false)
                                engine.createTab(
                                    initialUrl = BrowserUrlResolver.GEMINI_WEB_URI,
                                    selectTab = true
                                )
                            },
                            onSendNativePrompt = { viewModel.sendNativeAiPrompt(it) },
                            onClearChat = { viewModel.clearNativeChat() },
                            onOpenAiSettings = { viewModel.setShowAiSettingsDialog(true) },
                            onCloseSidebar = { viewModel.toggleAiSidebar(false) },
                            modifier = Modifier
                                .weight(sidebarRatio.coerceIn(0.28f, 0.62f))
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }

        // Compact Portrait/Phone AI Bottom Sheet when screen width < 680dp
        if (!isSplitCapable && isAiSidebarOpen) {
            ModalBottomSheet(
                onDismissRequest = { viewModel.toggleAiSidebar(false) },
                containerColor = WolfSurface
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.88f)
                ) {
                    HybridAiSidebar(
                        activeTab = activeTab,
                        geminiSession = engine.geminiSession,
                        geminiUrl = geminiUrl,
                        geminiLoading = geminiLoading,
                        aiSettings = aiSettings,
                        chatMessages = chatMessages,
                        isAiGenerating = isAiGenerating,
                        onSelectMode = { viewModel.setSplitPanelMode(it) },
                        onSendPageToGeminiWeb = { act, custom ->
                            viewModel.sendActivePageToGeminiWeb(act, custom)
                        },
                        onReloadGeminiWeb = { engine.reloadGeminiSplitSession() },
                        onNavigateGeminiWeb = { engine.navigateGeminiSplitTo(it) },
                        onOpenGeminiInFullTab = {
                            viewModel.toggleAiSidebar(false)
                            engine.createTab(
                                initialUrl = BrowserUrlResolver.GEMINI_WEB_URI,
                                selectTab = true
                            )
                        },
                        onSendNativePrompt = { viewModel.sendNativeAiPrompt(it) },
                        onClearChat = { viewModel.clearNativeChat() },
                        onOpenAiSettings = { viewModel.setShowAiSettingsDialog(true) },
                        onCloseSidebar = { viewModel.toggleAiSidebar(false) }
                    )
                }
            }
        }

        // Sheets & Dialogs
        if (showTabSwitcherSheet) {
            CompactTabSwitcherSheet(
                tabs = tabs,
                activeTabId = activeTab?.id,
                onSelectTab = { engine.selectTab(it) },
                onCloseTab = { engine.closeTab(it) },
                onNewTab = { engine.createTab(isPrivate = false, selectTab = true) },
                onNewPrivateTab = { engine.createTab(isPrivate = true, selectTab = true) },
                onDismiss = { viewModel.setShowTabSwitcherSheet(false) }
            )
        }

        if (showShieldSheet) {
            LibreWolfShieldSheet(
                state = privacyState,
                blockedInCurrentTab = activeTab?.blockedTrackersCount ?: 0,
                onUpdate = { viewModel.updatePrivacyState(it) },
                onOpenAboutConfig = {
                    engine.createTab(initialUrl = "about:config", selectTab = true)
                },
                onDismiss = { viewModel.setShowShieldSheet(false) }
            )
        }

        if (showExtensionsSheet) {
            ExtensionsManagerSheet(
                installedExtensions = installedExtensions,
                isInstalling = isInstallingExtension,
                onToggleEnabled = { ext, en -> engine.setExtensionEnabled(ext, en) },
                onTogglePrivateAllowed = { ext, allow -> engine.setExtensionPrivateAllowed(ext, allow) },
                onOpenExtensionPopup = { ext -> engine.triggerExtensionActionOrOptions(ext) },
                onOpenExtensionOptions = { ext -> engine.openExtensionOptionsInTab(ext) },
                onUninstallExtension = { ext -> engine.uninstallExtension(ext) },
                onInstallBundledUblock = { engine.installBundledUblockOrigin(silentOnboarding = false) },
                onInstallFromUrl = { url -> engine.installExtensionFromUrl(url) },
                onPickLocalXpiFile = onRequestPickLocalXpi,
                onBrowseMozillaAddons = {
                    engine.createTab(
                        initialUrl = BrowserUrlResolver.AMO_EXTENSIONS_URI,
                        selectTab = true
                    )
                },
                onDismiss = { viewModel.setShowExtensionsSheet(false) }
            )
        }

        if (showAiSettingsDialog) {
            AiSettingsDialog(
                settings = aiSettings,
                onOpenGoogleTokenLogin = {
                    viewModel.toggleAiSidebar(false)
                    engine.createTab(
                        initialUrl = "https://aistudio.google.com/app/apikey",
                        selectTab = true
                    )
                },
                onSave = { updated -> viewModel.updateAiSettings { updated } },
                onDismiss = { viewModel.setShowAiSettingsDialog(false) }
            )
        }

        pendingExtensionPrompt?.let { prompt ->
            ExtensionInstallPromptDialog(prompt = prompt)
        }

        activeExtensionPopup?.let { popup ->
            ExtensionPopupDialog(
                popup = popup,
                onDismiss = { engine.dismissExtensionPopup() }
            )
        }

        webDialogPrompt?.let { dialog ->
            WebPromptDialogHost(dialog)
        }
    }
}

@Composable
private fun WebPromptDialogHost(prompt: WebDialogPrompt) {
    when (prompt) {
        is WebDialogPrompt.Alert -> {
            AlertDialog(
                onDismissRequest = prompt.onDismiss,
                containerColor = WolfSurface,
                title = { Text(prompt.title, fontWeight = FontWeight.Bold) },
                text = { Text(prompt.message) },
                confirmButton = {
                    TextButton(onClick = prompt.onDismiss) {
                        Text("OK", color = WolfCyan)
                    }
                }
            )
        }

        is WebDialogPrompt.Confirm -> {
            AlertDialog(
                onDismissRequest = { prompt.onResult(false) },
                containerColor = WolfSurface,
                title = { Text(prompt.title, fontWeight = FontWeight.Bold) },
                text = { Text(prompt.message) },
                confirmButton = {
                    TextButton(onClick = { prompt.onResult(true) }) {
                        Text("Confirmar", color = WolfCyan)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { prompt.onResult(false) }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        is WebDialogPrompt.TextInput -> {
            var value by remember(prompt) { mutableStateOf(prompt.defaultValue) }
            AlertDialog(
                onDismissRequest = { prompt.onResult(null) },
                containerColor = WolfSurface,
                title = { Text(prompt.title, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (prompt.message.isNotBlank()) {
                            Text(prompt.message)
                        }
                        OutlinedTextField(
                            value = value,
                            onValueChange = { value = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { prompt.onResult(value) }) {
                        Text("OK", color = WolfCyan)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { prompt.onResult(null) }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        is WebDialogPrompt.ChoiceSelect -> {
            val selectedIds = remember(prompt) {
                mutableStateListOf<String>().apply {
                    addAll(prompt.choices.filter { it.selected }.map { it.id })
                }
            }
            AlertDialog(
                onDismissRequest = { prompt.onSelectIds(null) },
                containerColor = WolfSurface,
                title = { Text(prompt.title, fontWeight = FontWeight.Bold) },
                text = {
                    LazyColumn(modifier = Modifier.height(280.dp)) {
                        items(prompt.choices, key = { it.id }) { option ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !option.disabled) {
                                        if (prompt.isMultiple) {
                                            if (option.id in selectedIds) selectedIds.remove(option.id)
                                            else selectedIds.add(option.id)
                                        } else {
                                            prompt.onSelectIds(arrayOf(option.id))
                                        }
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                            ) {
                                if (prompt.isMultiple) {
                                    Checkbox(
                                        checked = option.id in selectedIds,
                                        enabled = !option.disabled,
                                        onCheckedChange = { checked ->
                                            if (checked) selectedIds.add(option.id)
                                            else selectedIds.remove(option.id)
                                        }
                                    )
                                } else {
                                    RadioButton(
                                        selected = option.id in selectedIds,
                                        enabled = !option.disabled,
                                        onClick = { prompt.onSelectIds(arrayOf(option.id)) }
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = option.label,
                                    color = if (option.disabled) Color.Gray else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    if (prompt.isMultiple) {
                        TextButton(onClick = { prompt.onSelectIds(selectedIds.toTypedArray()) }) {
                            Text("Aplicar", color = WolfCyan)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { prompt.onSelectIds(null) }) {
                        Text("Fechar")
                    }
                }
            )
        }
    }
}
