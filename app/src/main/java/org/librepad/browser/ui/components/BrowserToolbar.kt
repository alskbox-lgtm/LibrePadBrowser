package org.librepad.browser.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.librepad.browser.engine.BrowserTab
import org.librepad.browser.engine.InstalledExtensionUi
import org.librepad.browser.privacy.BrowserUrlResolver
import org.librepad.browser.privacy.SearchEngine
import org.librepad.browser.ui.theme.GeminiViolet
import org.librepad.browser.ui.theme.GeminiVioletContainer
import org.librepad.browser.ui.theme.ShieldEmerald
import org.librepad.browser.ui.theme.WolfCyan
import org.librepad.browser.ui.theme.WolfNavyBg
import org.librepad.browser.ui.theme.WolfSurface
import org.librepad.browser.ui.theme.WolfSurfaceVariant

@Composable
fun BrowserToolbar(
    activeTab: BrowserTab?,
    tabCount: Int,
    isTabletLayout: Boolean,
    isAiSidebarOpen: Boolean,
    searchEngine: SearchEngine,
    duckDuckGoAiMode: Boolean,
    enabledExtensions: List<InstalledExtensionUi>,
    omniboxFocusRequester: FocusRequester,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onSubmitUrl: (String) -> Unit,
    onToggleGoogleDdg: () -> Unit,
    onToggleDdgAiMode: () -> Unit,
    onOpenShield: () -> Unit,
    onClickExtensionIcon: (InstalledExtensionUi) -> Unit,
    onOpenExtensionsManager: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleFindBar: () -> Unit,
    onToggleAiSidebar: () -> Unit,
    onOpenCompactTabs: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var isEditing by remember { mutableStateOf(false) }
    var selectAllOnTap by remember { mutableStateOf(false) }
    val displayUrl = remember(activeTab?.url) {
        val raw = activeTab?.url.orEmpty()
        if (raw == BrowserUrlResolver.HOME_URI) "" else raw
    }
    var textValue by remember { mutableStateOf(TextFieldValue(displayUrl)) }

    LaunchedEffect(displayUrl, isEditing) {
        if (!isEditing) {
            textValue = TextFieldValue(displayUrl)
        }
    }

    LaunchedEffect(isEditing) {
        if (isEditing && selectAllOnTap) {
            kotlinx.coroutines.delay(140)
            selectAllOnTap = false
        }
    }

    Surface(
        color = WolfSurface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                // Navigation Controls (always accessible on tablets; Back/Reload on phones)
                IconButton(
                    onClick = onBack,
                    enabled = activeTab?.canGoBack == true,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Voltar",
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (isTabletLayout) {
                    IconButton(
                        onClick = onForward,
                        enabled = activeTab?.canGoForward == true,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Avançar",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onReloadOrStop,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (activeTab?.isLoading == true) Icons.Default.Close else Icons.Default.Refresh,
                        contentDescription = if (activeTab?.isLoading == true) "Parar" else "Recarregar",
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.width(4.dp))

                // LibreWolf Shield Pill (shows live tracker block count)
                val blocked = activeTab?.blockedTrackersCount ?: 0
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(WolfNavyBg)
                        .border(1.dp, ShieldEmerald.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
                        .clickable { onOpenShield() }
                        .padding(horizontal = 9.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Escudo LibreWolf",
                        tint = ShieldEmerald,
                        modifier = Modifier.size(17.dp)
                    )
                    if (blocked > 0 || isTabletLayout) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (blocked > 0) "$blocked" else "DoH",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ShieldEmerald
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                // Omnibox Address & Search Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(WolfNavyBg)
                        .border(
                            width = if (isEditing) 1.4.dp else 1.dp,
                            color = if (isEditing) WolfCyan else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 11.dp)
                ) {
                    val secure = activeTab?.isSecure ?: true
                    Icon(
                        imageVector = when {
                            activeTab?.isHomePage == true -> Icons.Default.Search
                            secure -> Icons.Default.Lock
                            else -> Icons.Default.LockOpen
                        },
                        contentDescription = null,
                        tint = when {
                            activeTab?.isHomePage == true -> WolfCyan
                            secure -> ShieldEmerald
                            else -> Color(0xFFFBBF24)
                        },
                        modifier = Modifier.size(15.dp)
                    )

                    Spacer(Modifier.width(8.dp))

                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (textValue.text.isEmpty()) {
                            Text(
                                text = "Pesquisar (${searchEngine.badge}) ou digitar endereço / about:config",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.5.sp,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = textValue,
                            onValueChange = { next ->
                                textValue = if (selectAllOnTap && next.text == textValue.text && next.text.isNotEmpty()) {
                                    selectAllOnTap = false
                                    next.copy(selection = TextRange(0, next.text.length))
                                } else {
                                    selectAllOnTap = false
                                    next
                                }
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp
                            ),
                            cursorBrush = SolidColor(WolfCyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    onSubmitUrl(textValue.text)
                                    focusManager.clearFocus()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(omniboxFocusRequester)
                                .onFocusChanged { state ->
                                    isEditing = state.isFocused
                                    if (state.isFocused && textValue.text.isNotEmpty()) {
                                        selectAllOnTap = true
                                        textValue = textValue.copy(
                                            selection = TextRange(0, textValue.text.length)
                                        )
                                    } else if (!state.isFocused) {
                                        selectAllOnTap = false
                                    }
                                }
                        )
                    }

                    if (isEditing && textValue.text.isNotEmpty()) {
                        IconButton(
                            onClick = { textValue = TextFieldValue("") },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Limpar",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(5.dp))

                // Quick Google <-> DuckDuckGo Switch Pill (+ DDG AI Mode badge)
                val isGoogle = searchEngine == SearchEngine.GOOGLE
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(WolfNavyBg)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (!isGoogle) Color(0xFFEA580C).copy(alpha = 0.25f) else Color.Transparent)
                            .clickable { if (isGoogle) onToggleGoogleDdg() }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "DDG",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isGoogle) Color(0xFFFB923C) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isGoogle) Color(0xFF2563EB).copy(alpha = 0.28f) else Color.Transparent)
                            .clickable { if (!isGoogle) onToggleGoogleDdg() }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "G",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isGoogle) Color(0xFF60A5FA) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!isGoogle && isTabletLayout) {
                        Spacer(Modifier.width(3.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (duckDuckGoAiMode) GeminiVioletContainer else Color.Transparent
                                )
                                .clickable { onToggleDdgAiMode() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "✨IA",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (duckDuckGoAiMode) GeminiViolet else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                // Pinned WebExtension Action Icons on Tablet Toolbar (e.g., uBlock Origin live popup!)
                if (isTabletLayout) {
                    enabledExtensions.take(3).forEach { ext ->
                        BadgedBox(
                            badge = {
                                if (ext.badgeText.isNotBlank()) {
                                    Badge(
                                        containerColor = WolfCyan,
                                        contentColor = WolfNavyBg
                                    ) {
                                        Text(ext.badgeText.take(4), fontSize = 9.sp)
                                    }
                                }
                            },
                            modifier = Modifier.padding(end = 2.dp)
                        ) {
                            IconButton(
                                onClick = { onClickExtensionIcon(ext) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                if (ext.iconBitmap != null) {
                                    Image(
                                        bitmap = ext.iconBitmap.asImageBitmap(),
                                        contentDescription = ext.name,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Extension,
                                        contentDescription = ext.name,
                                        tint = WolfCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Extensions Manager Button
                IconButton(
                    onClick = onOpenExtensionsManager,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Extension,
                        contentDescription = "Gerenciar Extensões",
                        tint = if (enabledExtensions.isNotEmpty()) WolfCyan else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (isTabletLayout) {
                    // Desktop / Tablet Viewport Mode Toggle
                    IconButton(
                        onClick = onToggleDesktopMode,
                        modifier = Modifier.size(36.dp)
                    ) {
                        val desktop = activeTab?.isDesktopMode ?: true
                        Icon(
                            imageVector = if (desktop) Icons.Default.DesktopWindows else Icons.Default.PhoneAndroid,
                            contentDescription = "Alternar modo Desktop/Mobile",
                            tint = if (desktop) WolfCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Find in Page
                    IconButton(
                        onClick = onToggleFindBar,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Localizar na página (Ctrl+F)",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                } else {
                    // Compact Phone/Portrait Tab Counter Pill
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.5.dp, WolfCyan, RoundedCornerShape(8.dp))
                            .clickable { onOpenCompactTabs() }
                    ) {
                        Text(
                            text = "$tabCount",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = WolfCyan
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }

                // Hybrid Gemini & Contextual AI Split-View Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isAiSidebarOpen) GeminiViolet else GeminiVioletContainer
                        )
                        .border(
                            width = 1.dp,
                            color = GeminiViolet.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onToggleAiSidebar() }
                        .padding(horizontal = if (isTabletLayout) 12.dp else 9.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Abrir Gemini & IA Split-View",
                        tint = if (isAiSidebarOpen) Color(0xFF1A0F3B) else GeminiViolet,
                        modifier = Modifier.size(17.dp)
                    )
                    if (isTabletLayout) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Gemini IA",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isAiSidebarOpen) Color(0xFF1A0F3B) else Color(0xFFEDE9FE)
                        )
                    }
                }
            }

            if (activeTab?.isLoading == true) {
                LinearProgressIndicator(
                    progress = { (activeTab.progress.coerceIn(5, 100)) / 100f },
                    color = WolfCyan,
                    trackColor = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }
        }
    }
}

@Composable
fun FindInPageBar(
    onSearch: (query: String, backwards: Boolean) -> Unit,
    onClose: () -> Unit
) {
    var query by remember { mutableStateOf("") }

    Surface(
        color = WolfSurfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = WolfCyan,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearch(it, false)
                },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = SolidColor(WolfCyan),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text("Localizar texto na página…", color = Color(0xFF94A3B8), fontSize = 13.5.sp)
                    }
                    inner()
                }
            )
            IconButton(onClick = { onSearch(query, true) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Anterior")
            }
            IconButton(onClick = { onSearch(query, false) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Próximo")
            }
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Fechar busca")
            }
        }
    }
}
