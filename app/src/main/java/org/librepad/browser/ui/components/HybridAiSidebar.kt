package org.librepad.browser.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.librepad.browser.ai.AiBackendProvider
import org.librepad.browser.ai.AiChatMessage
import org.librepad.browser.ai.AiSettingsState
import org.librepad.browser.ai.QuickAiAction
import org.librepad.browser.ai.SplitPanelMode
import org.librepad.browser.engine.BrowserTab
import org.librepad.browser.privacy.BrowserUrlResolver
import org.librepad.browser.ui.theme.GeminiViolet
import org.librepad.browser.ui.theme.GeminiVioletContainer
import org.librepad.browser.ui.theme.ShieldEmerald
import org.librepad.browser.ui.theme.WolfCyan
import org.librepad.browser.ui.theme.WolfNavyBg
import org.librepad.browser.ui.theme.WolfSurface
import org.librepad.browser.ui.theme.WolfSurfaceVariant
import org.mozilla.geckoview.GeckoSession

@Composable
fun HybridAiSidebar(
    activeTab: BrowserTab?,
    geminiSession: GeckoSession,
    geminiUrl: String,
    geminiLoading: Boolean,
    aiSettings: AiSettingsState,
    chatMessages: List<AiChatMessage>,
    isAiGenerating: Boolean,
    onSelectMode: (SplitPanelMode) -> Unit,
    onSendPageToGeminiWeb: (QuickAiAction?, String?) -> Unit,
    onReloadGeminiWeb: () -> Unit,
    onNavigateGeminiWeb: (String) -> Unit,
    onOpenGeminiInFullTab: () -> Unit,
    onSendNativePrompt: (String) -> Unit,
    onClearChat: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onCloseSidebar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = WolfSurface,
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Mode Switcher Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WolfNavyBg)
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(WolfSurface)
                        .padding(3.dp)
                ) {
                    SplitPanelMode.entries.forEach { mode ->
                        val selected = aiSettings.preferredSplitMode == mode
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) GeminiVioletContainer else Color.Transparent
                                )
                                .clickable { onSelectMode(mode) }
                                .padding(vertical = 7.dp, horizontal = 6.dp)
                        ) {
                            Text(
                                text = if (mode == SplitPanelMode.GEMINI_WEB) "✨ Gemini Web" else "🧠 IA da Página",
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) GeminiViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.width(4.dp))

                IconButton(onClick = onOpenAiSettings, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Configurar IA & Gemini",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(onClick = onCloseSidebar, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Fechar painel IA",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (aiSettings.preferredSplitMode == SplitPanelMode.GEMINI_WEB) {
                GeminiWebSplitContent(
                    activeTab = activeTab,
                    geminiSession = geminiSession,
                    geminiUrl = geminiUrl,
                    geminiLoading = geminiLoading,
                    onSendPageToGeminiWeb = onSendPageToGeminiWeb,
                    onReloadGeminiWeb = onReloadGeminiWeb,
                    onNavigateGeminiWeb = onNavigateGeminiWeb,
                    onOpenGeminiInFullTab = onOpenGeminiInFullTab,
                    modifier = Modifier.weight(1f)
                )
            } else {
                NativeContextualChatContent(
                    activeTab = activeTab,
                    aiSettings = aiSettings,
                    chatMessages = chatMessages,
                    isAiGenerating = isAiGenerating,
                    onSendPrompt = onSendNativePrompt,
                    onClearChat = onClearChat,
                    onOpenAiSettings = onOpenAiSettings,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun GeminiWebSplitContent(
    activeTab: BrowserTab?,
    geminiSession: GeckoSession,
    geminiUrl: String,
    geminiLoading: Boolean,
    onSendPageToGeminiWeb: (QuickAiAction?, String?) -> Unit,
    onReloadGeminiWeb: () -> Unit,
    onNavigateGeminiWeb: (String) -> Unit,
    onOpenGeminiInFullTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedText = activeTab?.pageContext?.selection.orEmpty()

    Column(modifier = modifier.fillMaxSize()) {
        // Smart Page -> Gemini Web Action Bridge Strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(WolfSurfaceVariant.copy(alpha = 0.7f))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (selectedText.isNotBlank()) {
                    AssistChip(
                        onClick = { onSendPageToGeminiWeb(QuickAiAction.EXPLAIN_SELECTION, null) },
                        label = {
                            Text("✨ Enviar Seleção", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = GeminiVioletContainer,
                            labelColor = GeminiViolet
                        )
                    )
                }

                AssistChip(
                    onClick = { onSendPageToGeminiWeb(QuickAiAction.SUMMARIZE, null) },
                    label = { Text("Resumir Aba no Gemini", fontSize = 11.5.sp) }
                )

                AssistChip(
                    onClick = { onSendPageToGeminiWeb(QuickAiAction.KEY_POINTS, null) },
                    label = { Text("Pontos-Chave", fontSize = 11.5.sp) }
                )

                AssistChip(
                    onClick = { onSendPageToGeminiWeb(QuickAiAction.TRANSLATE_PT, null) },
                    label = { Text("Traduzir PT-BR", fontSize = 11.5.sp) }
                )

                AssistChip(
                    onClick = { onNavigateGeminiWeb(BrowserUrlResolver.GOOGLE_ACCOUNT_URI) },
                    leadingIcon = {
                        Icon(Icons.Default.AccountCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                    },
                    label = { Text("Conta Google", fontSize = 11.5.sp) }
                )

                if (!geminiUrl.contains("gemini.google.com")) {
                    AssistChip(
                        onClick = { onNavigateGeminiWeb(BrowserUrlResolver.GEMINI_WEB_URI) },
                        label = { Text("Voltar ao Gemini", fontSize = 11.5.sp, color = WolfCyan) }
                    )
                }

                IconButton(onClick = onReloadGeminiWeb, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Recarregar Gemini", modifier = Modifier.size(16.dp))
                }

                IconButton(onClick = onOpenGeminiInFullTab, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Abrir em aba cheia", modifier = Modifier.size(16.dp))
                }
            }
        }

        if (geminiLoading) {
            LinearProgressIndicator(
                color = GeminiViolet,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        }

        // Dedicated GeckoView running https://gemini.google.com/app with persistent Google Login
        GeckoWebViewport(
            session = geminiSession,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

@Composable
private fun NativeContextualChatContent(
    activeTab: BrowserTab?,
    aiSettings: AiSettingsState,
    chatMessages: List<AiChatMessage>,
    isAiGenerating: Boolean,
    onSendPrompt: (String) -> Unit,
    onClearChat: () -> Unit,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var inputPrompt by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val pageCtx = activeTab?.pageContext

    LaunchedEffect(chatMessages.size, isAiGenerating) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Active Page Context Status Strip
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(WolfSurfaceVariant.copy(alpha = 0.65f))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (activeTab?.isHomePage == true) "Aba Inicial (Sem artigo aberto)"
                    else "Lendo: ${activeTab?.displayTitle.orEmpty()}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WolfCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val statusSub = buildString {
                    append(aiSettings.backendProvider.title)
                    if ((pageCtx?.wordCount ?: 0) > 0) {
                        append(" • ~${pageCtx?.wordCount} palavras")
                    }
                    if (!pageCtx?.selection.isNullOrBlank()) {
                        append(" • Seleção ativa")
                    }
                }
                Text(
                    text = statusSub,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onOpenAiSettings() }
                )
            }

            IconButton(onClick = onClearChat, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Default.DeleteSweep,
                    contentDescription = "Limpar conversa",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Quick Contextual Action Chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            QuickAiAction.entries.forEach { action ->
                AssistChip(
                    onClick = { onSendPrompt(action.instruction) },
                    enabled = !isAiGenerating,
                    label = { Text(action.label, fontSize = 11.5.sp) }
                )
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(chatMessages, key = { it.id }) { msg ->
                val bg = when {
                    msg.isUser -> Color(0xFF173654)
                    msg.isError -> Color(0xFF3B1822)
                    else -> WolfNavyBg
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .border(
                            width = 1.dp,
                            color = if (msg.isUser) WolfCyan.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(14.dp)
                        )
                        .padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (msg.isUser) "Você" else msg.providerBadge.ifBlank { "IA" },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (msg.isUser) WolfCyan else GeminiViolet
                        )
                        if (!msg.isUser) {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Resposta IA", msg.text))
                                },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = "Copiar resposta",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = msg.text,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (isAiGenerating) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = GeminiViolet
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Analisando contexto da aba…",
                            fontSize = 12.5.sp,
                            color = GeminiViolet
                        )
                    }
                }
            }
        }

        // Chat Input Bar
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .fillMaxWidth()
                .background(WolfNavyBg)
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            OutlinedTextField(
                value = inputPrompt,
                onValueChange = { inputPrompt = it },
                maxLines = 4,
                placeholder = {
                    Text("Pergunte sobre a página aberta…", fontSize = 13.sp)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (inputPrompt.isNotBlank()) {
                        onSendPrompt(inputPrompt)
                        inputPrompt = ""
                    }
                },
                enabled = !isAiGenerating && inputPrompt.isNotBlank(),
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(GeminiVioletContainer)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Enviar",
                    tint = GeminiViolet
                )
            }
        }
    }
}

@Composable
fun AiSettingsDialog(
    settings: AiSettingsState,
    onOpenGoogleTokenLogin: () -> Unit,
    onSave: (AiSettingsState) -> Unit,
    onDismiss: () -> Unit
) {
    var provider by remember { mutableStateOf(settings.backendProvider) }
    var geminiKey by remember { mutableStateOf(settings.geminiApiKey) }
    var geminiModel by remember { mutableStateOf(settings.geminiModel) }
    var ollamaUrl by remember { mutableStateOf(settings.ollamaEndpoint) }
    var ollamaModel by remember { mutableStateOf(settings.ollamaModel) }
    var openAiUrl by remember { mutableStateOf(settings.openAiEndpoint) }
    var openAiKey by remember { mutableStateOf(settings.openAiApiKey) }
    var openAiModel by remember { mutableStateOf(settings.openAiModel) }
    var autoSubmitWeb by remember { mutableStateOf(settings.autoSubmitGeminiWeb) }
    var autoIncludePage by remember { mutableStateOf(settings.includePageContextAutomatically) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WolfSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = GeminiViolet)
                Spacer(Modifier.width(8.dp))
                Text("Configuração Nativa de IA & Gemini", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Motor do Assistente Contextual & DuckDuckGo IA:",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = WolfCyan
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AiBackendProvider.entries.forEach { item ->
                        FilterChip(
                            selected = provider == item,
                            onClick = { provider = item },
                            label = { Text("${item.title} — ${item.subtitle}", fontSize = 12.sp) }
                        )
                    }
                }

                when (provider) {
                    AiBackendProvider.GEMINI_API -> {
                        FilledTonalButton(
                            onClick = {
                                onDismiss()
                                onOpenGoogleTokenLogin()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = WolfCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Entrar com Google para conectar Token (AI Studio)")
                        }
                        Text(
                            text = "Ao criar ou copiar sua chave no Google AI Studio logado, o LibrePad captura e salva o token automaticamente.",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = geminiKey,
                            onValueChange = { geminiKey = it },
                            label = { Text("Token do Google (API Key AIza... ou OAuth ya29...)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = geminiModel,
                            onValueChange = { geminiModel = it },
                            label = { Text("Modelo (ex: gemini-2.5-flash ou gemini-2.5-pro)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    AiBackendProvider.OLLAMA_LOCAL -> {
                        OutlinedTextField(
                            value = ollamaUrl,
                            onValueChange = { ollamaUrl = it },
                            label = { Text("Endpoint Ollama (ex: http://127.0.0.1:11434)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = ollamaModel,
                            onValueChange = { ollamaModel = it },
                            label = { Text("Modelo Local (ex: gemma3:4b, llama3.2, qwen2.5)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    AiBackendProvider.OPENAI_COMPAT -> {
                        OutlinedTextField(
                            value = openAiUrl,
                            onValueChange = { openAiUrl = it },
                            label = { Text("Base URL /v1 (ex: http://192.168.1.10:8080/v1)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = openAiModel,
                            onValueChange = { openAiModel = it },
                            label = { Text("Nome do Modelo") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = openAiKey,
                            onValueChange = { openAiKey = it },
                            label = { Text("Bearer Token (opcional em rede local)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    AiBackendProvider.OFFLINE_EXTRACTIVE -> {
                        Text(
                            text = "Processamento 100% local no tablet (TF-IDF + extração estrutural), sem chave de API e sem tráfego externo.",
                            fontSize = 12.5.sp,
                            color = ShieldEmerald
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = autoIncludePage, onCheckedChange = { autoIncludePage = it })
                    Text("Anexar texto limpo da aba aberta automaticamente", fontSize = 12.5.sp)
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = autoSubmitWeb, onCheckedChange = { autoSubmitWeb = it })
                    Text("Enviar automaticamente ao injetar prompt no Gemini Web", fontSize = 12.5.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        settings.copy(
                            backendProvider = provider,
                            geminiApiKey = geminiKey,
                            geminiModel = geminiModel,
                            ollamaEndpoint = ollamaUrl,
                            ollamaModel = ollamaModel,
                            openAiEndpoint = openAiUrl,
                            openAiApiKey = openAiKey,
                            openAiModel = openAiModel,
                            autoSubmitGeminiWeb = autoSubmitWeb,
                            includePageContextAutomatically = autoIncludePage
                        )
                    )
                    onDismiss()
                }
            ) {
                Text("Salvar", color = WolfCyan, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
