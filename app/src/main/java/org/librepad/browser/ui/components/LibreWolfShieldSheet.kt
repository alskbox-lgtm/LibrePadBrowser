package org.librepad.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.librepad.browser.privacy.DohMode
import org.librepad.browser.privacy.DohProvider
import org.librepad.browser.privacy.LibreWolfPrivacyState
import org.librepad.browser.privacy.SearchEngine
import org.librepad.browser.ui.theme.ShieldEmerald
import org.librepad.browser.ui.theme.WolfCyan
import org.librepad.browser.ui.theme.WolfNavyBg
import org.librepad.browser.ui.theme.WolfSurface

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibreWolfShieldSheet(
    state: LibreWolfPrivacyState,
    blockedInCurrentTab: Int,
    onUpdate: ((LibreWolfPrivacyState) -> LibreWolfPrivacyState) -> Unit,
    onOpenAboutConfig: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = WolfSurface
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = ShieldEmerald,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Arquitetura de Privacidade LibreWolf",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$blockedInCurrentTab rastreadores bloqueados nesta página pelo Gecko Strict + uBlock",
                                fontSize = 12.sp,
                                color = ShieldEmerald
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onOpenAboutConfig()
                            onDismiss()
                        }
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("about:config", fontSize = 12.sp)
                    }
                }
            }

            item {
                PrivacyToggleRow(
                    title = "Bloqueio Total de Telemetria (Padrão LibreWolf)",
                    subtitle = "Desativa 100% de telemetria Mozilla, estudos Normandy/Shield, relatórios ocultos, pré-busca DNS e pings.",
                    checked = state.blockAllTelemetry,
                    onCheckedChange = { v -> onUpdate { it.copy(blockAllTelemetry = v) } }
                )
            }

            item {
                PrivacyToggleRow(
                    title = "Manter Login Google & Sessões Salvas (dFPI Ativo)",
                    subtitle = "Preserva cookies primários ao fechar o app (mantendo Google e Gemini logados), enquanto isola cookies de terceiros em containers por domínio.",
                    checked = state.persistentSessionsEnabled,
                    onCheckedChange = { v -> onUpdate { it.copy(persistentSessionsEnabled = v) } }
                )
            }

            item {
                PrivacyToggleRow(
                    title = "Fingerprinting Protection Moderna (FPP)",
                    subtitle = "Protege contra impressão digital de navegador sem quebrar OAuth Google, WebGL do Gemini ou layout de tablets.",
                    checked = state.fingerprintingProtectionFpp,
                    onCheckedChange = { v -> onUpdate { it.copy(fingerprintingProtectionFpp = v) } }
                )
            }

            item {
                PrivacyToggleRow(
                    title = "HTTPS-Only + Global Privacy Control (Sec-GPC: 1)",
                    subtitle = "Força conexões criptografadas HTTPS e exige que sites não vendam seus dados.",
                    checked = state.httpsOnlyMode && state.globalPrivacyControl,
                    onCheckedChange = { v ->
                        onUpdate { it.copy(httpsOnlyMode = v, globalPrivacyControl = v) }
                    }
                )
            }

            item {
                PrivacyToggleRow(
                    title = "Limpeza de Rastreadores em Links & Recusa de Banners",
                    subtitle = "Remove utm_*, fbclid, gclid das URLs (preservando parâmetros OAuth) e rejeita avisos de cookies automaticamente.",
                    checked = state.stripTrackingParams,
                    onCheckedChange = { v ->
                        onUpdate { it.copy(stripTrackingParams = v, rejectCookieBanners = v) }
                    }
                )
            }

            item {
                PrivacyToggleRow(
                    title = "Modo RFP Estrito Clássico (Opcional / Avançado)",
                    subtitle = "Ativa privacy.resistFingerprinting e desativa WebGL. Atenção: pode exigir verificações extras no login Google.",
                    checked = state.strictResistFingerprintingRfp,
                    onCheckedChange = { v -> onUpdate { it.copy(strictResistFingerprintingRfp = v) } }
                )
            }

            // DNS over HTTPS (DoH / TRR)
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "DNS-over-HTTPS Criptografado (DoH / Gecko TRR)",
                    fontWeight = FontWeight.Bold,
                    color = WolfCyan,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DohMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.dohMode == mode,
                            onClick = { onUpdate { it.copy(dohMode = mode) } },
                            label = { Text(mode.label, fontSize = 12.sp) }
                        )
                    }
                }

                if (state.dohMode != DohMode.OFF) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Provedor DoH:",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DohProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = state.dohProvider == provider,
                                onClick = { onUpdate { it.copy(dohProvider = provider) } },
                                label = { Text(provider.title, fontSize = 12.sp) }
                            )
                        }
                    }

                    if (state.dohProvider == DohProvider.CUSTOM) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = state.customDohUri,
                            onValueChange = { uri -> onUpdate { it.copy(customDohUri = uri) } },
                            label = { Text("Endpoint DoH Personalizado (https://.../dns-query)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Search Engine Selector
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Mecanismo de Busca Padrão",
                    fontWeight = FontWeight.Bold,
                    color = WolfCyan,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SearchEngine.entries.forEach { engine ->
                        FilterChip(
                            selected = state.searchEngine == engine,
                            onClick = { onUpdate { it.copy(searchEngine = engine) } },
                            label = { Text(engine.title, fontSize = 12.sp) }
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(WolfNavyBg)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.8.sp
            )
            Text(
                text = subtitle,
                fontSize = 11.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
