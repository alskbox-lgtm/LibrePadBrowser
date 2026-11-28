package org.librepad.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.librepad.browser.privacy.BrowserUrlResolver
import org.librepad.browser.privacy.DohMode
import org.librepad.browser.privacy.LibreWolfPrivacyState
import org.librepad.browser.privacy.SearchEngine
import org.librepad.browser.ui.theme.GeminiViolet
import org.librepad.browser.ui.theme.GeminiVioletContainer
import org.librepad.browser.ui.theme.PrivatePurple
import org.librepad.browser.ui.theme.ShieldEmerald
import org.librepad.browser.ui.theme.WolfCyan
import org.librepad.browser.ui.theme.WolfNavyBg
import org.librepad.browser.ui.theme.WolfSurface
import org.librepad.browser.ui.theme.WolfSurfaceVariant

private data class QuickTile(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartPageOverlay(
    isPrivateTab: Boolean,
    privacyState: LibreWolfPrivacyState,
    installedExtensionsCount: Int,
    onNavigate: (String) -> Unit,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onToggleDdgAiMode: () -> Unit,
    onOpenGeminiSplit: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenShield: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }

    val tiles = listOf(
        QuickTile(
            title = "Gemini Split-View",
            subtitle = "Painel lateral com Google IA",
            icon = Icons.Default.AutoAwesome,
            accent = GeminiViolet,
            onClick = onOpenGeminiSplit
        ),
        QuickTile(
            title = "Login Google",
            subtitle = "Sessão persistente (Gemini/SSO)",
            icon = Icons.Default.AccountCircle,
            accent = Color(0xFF60A5FA),
            onClick = { onNavigate(BrowserUrlResolver.GOOGLE_ACCOUNT_URI) }
        ),
        QuickTile(
            title = "Gemini Tela Cheia",
            subtitle = "gemini.google.com/app",
            icon = Icons.Default.AutoAwesome,
            accent = Color(0xFFC084FC),
            onClick = { onNavigate(BrowserUrlResolver.GEMINI_WEB_URI) }
        ),
        QuickTile(
            title = "Extensões Firefox",
            subtitle = "$installedExtensionsCount instaladas • Loja AMO",
            icon = Icons.Default.Extension,
            accent = WolfCyan,
            onClick = onOpenExtensions
        ),
        QuickTile(
            title = "Escudo LibreWolf",
            subtitle = "Zero Telemetria & DoH",
            icon = Icons.Default.Shield,
            accent = ShieldEmerald,
            onClick = onOpenShield
        ),
        QuickTile(
            title = "about:config",
            subtitle = "Motor Mozilla Gecko nativo",
            icon = Icons.Default.Tune,
            accent = Color(0xFFFBBF24),
            onClick = { onNavigate("about:config") }
        ),
        QuickTile(
            title = "Auditoria EFF",
            subtitle = "coveryourtracks.eff.org",
            icon = Icons.Default.Security,
            accent = Color(0xFFF87171),
            onClick = { onNavigate("https://coveryourtracks.eff.org/") }
        ),
        QuickTile(
            title = "GitHub",
            subtitle = "Código e repositórios",
            icon = Icons.Default.Code,
            accent = Color(0xFFE2E8F0),
            onClick = { onNavigate("https://github.com/") }
        ),
        QuickTile(
            title = "Wikipédia PT",
            subtitle = "Enciclopédia livre",
            icon = Icons.Default.Language,
            accent = Color(0xFF94A3B8),
            onClick = { onNavigate("https://pt.wikipedia.org/") }
        )
    )

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isPrivateTab) {
                        listOf(Color(0xFF190E29), WolfNavyBg)
                    } else {
                        listOf(Color(0xFF0E1B2E), WolfNavyBg)
                    }
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 820.dp)
        ) {
            // Hero Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(WolfSurfaceVariant)
                        .border(
                            1.5.dp,
                            if (isPrivateTab) PrivatePurple else WolfCyan,
                            RoundedCornerShape(16.dp)
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        tint = if (isPrivateTab) PrivatePurple else WolfCyan,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        text = if (isPrivateTab) "LibrePad • Modo Privado" else "LibrePad AI Browser",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "Arquitetura LibreWolf (Gecko) • Extensões • Google Gemini & Tablet Split-View",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // Quick Search Engine Switch (DuckDuckGo <-> Google) + DDG AI Mode Toggle
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val isDdg = privacyState.searchEngine == SearchEngine.DUCKDUCKGO
                val isGoogle = privacyState.searchEngine == SearchEngine.GOOGLE

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(WolfSurface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(50))
                        .padding(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isDdg) Color(0xFFEA580C).copy(alpha = 0.25f) else Color.Transparent)
                            .clickable { onSelectSearchEngine(SearchEngine.DUCKDUCKGO) }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "🦆 DuckDuckGo",
                            fontSize = 12.5.sp,
                            fontWeight = if (isDdg) FontWeight.Bold else FontWeight.Medium,
                            color = if (isDdg) Color(0xFFFB923C) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isGoogle) Color(0xFF2563EB).copy(alpha = 0.28f) else Color.Transparent)
                            .clickable { onSelectSearchEngine(SearchEngine.GOOGLE) }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "G Google",
                            fontSize = 12.5.sp,
                            fontWeight = if (isGoogle) FontWeight.Bold else FontWeight.Medium,
                            color = if (isGoogle) Color(0xFF60A5FA) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isDdg) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (privacyState.duckDuckGoAiMode) GeminiVioletContainer
                                else WolfSurface
                            )
                            .border(
                                1.dp,
                                if (privacyState.duckDuckGoAiMode) GeminiViolet.copy(alpha = 0.65f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                RoundedCornerShape(50)
                            )
                            .clickable { onToggleDdgAiMode() }
                            .padding(horizontal = 13.dp, vertical = 9.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (privacyState.duckDuckGoAiMode) GeminiViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (privacyState.duckDuckGoAiMode) "Modo IA DuckDuckGo: ON (Econômico)"
                            else "Modo IA DuckDuckGo: OFF",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (privacyState.duckDuckGoAiMode) GeminiViolet else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Hero Search Box
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    Text("Pesquisar com ${privacyState.searchEngine.title} ou abrir endereço…")
                },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = WolfCyan)
                },
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = WolfCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = WolfSurface,
                    unfocusedContainerColor = WolfSurface
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (searchQuery.isNotBlank()) {
                            onNavigate(searchQuery)
                        }
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(18.dp))

            // LibreWolf Architecture Status Pills
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                StatusPill(
                    icon = Icons.Default.Shield,
                    text = "Telemetria: 0% (Bloqueada)",
                    color = ShieldEmerald
                )
                StatusPill(
                    icon = Icons.Default.Dns,
                    text = if (privacyState.dohMode == DohMode.OFF) "DoH: Sistema"
                    else "DoH: ${privacyState.dohProvider.name}",
                    color = WolfCyan
                )
                StatusPill(
                    icon = Icons.Default.AccountCircle,
                    text = if (privacyState.persistentSessionsEnabled) "Login Google/Gemini: Persistente (dFPI)"
                    else "Cookies: Limpar ao Sair",
                    color = GeminiViolet
                )
                StatusPill(
                    icon = Icons.Default.Extension,
                    text = "uBlock & WebExtensions: Ativos",
                    color = Color(0xFFFBBF24)
                )
            }

            Spacer(Modifier.height(28.dp))

            // Tablet Quick Access Grid
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                tiles.forEach { tile ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .width(250.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(WolfSurface)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { tile.onClick() }
                            .padding(horizontal = 14.dp, vertical = 13.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(tile.accent.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = null,
                                tint = tile.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tile.title,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                            Text(
                                text = tile.subtitle,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(icon: ImageVector, text: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
            .padding(horizontal = 11.dp, vertical = 5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = color
        )
    }
}
