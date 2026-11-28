package org.librepad.browser.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.librepad.browser.engine.CuratedExtensionCatalog
import org.librepad.browser.engine.ExtensionPopupSession
import org.librepad.browser.engine.InstalledExtensionUi
import org.librepad.browser.engine.PendingExtensionPrompt
import org.librepad.browser.privacy.BrowserUrlResolver
import org.librepad.browser.ui.theme.ShieldEmerald
import org.librepad.browser.ui.theme.WolfCyan
import org.librepad.browser.ui.theme.WolfNavyBg
import org.librepad.browser.ui.theme.WolfSurface
import org.librepad.browser.ui.theme.WolfSurfaceVariant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsManagerSheet(
    installedExtensions: List<InstalledExtensionUi>,
    isInstalling: Boolean,
    onToggleEnabled: (InstalledExtensionUi, Boolean) -> Unit,
    onTogglePrivateAllowed: (InstalledExtensionUi, Boolean) -> Unit,
    onOpenExtensionPopup: (InstalledExtensionUi) -> Unit,
    onOpenExtensionOptions: (InstalledExtensionUi) -> Unit,
    onUninstallExtension: (InstalledExtensionUi) -> Unit,
    onInstallBundledUblock: () -> Unit,
    onInstallFromUrl: (String) -> Unit,
    onPickLocalXpiFile: () -> Unit,
    onBrowseMozillaAddons: () -> Unit,
    onDismiss: () -> Unit
) {
    var customXpiUrl by remember { mutableStateOf("") }
    val installedIds = remember(installedExtensions) {
        installedExtensions.map { it.id }.toSet()
    }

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
                        Icon(Icons.Default.Extension, contentDescription = null, tint = WolfCyan)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Extensões WebExtensions (Gecko)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Compatível com Mozilla Add-ons (AMO) e pacotes .xpi",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isInstalling) {
                item {
                    Column {
                        Text(
                            text = "Instalando e verificando assinatura da extensão…",
                            fontSize = 12.5.sp,
                            color = WolfCyan
                        )
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            color = WolfCyan,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Quick Actions: Official Store + Local File
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilledTonalButton(
                        onClick = {
                            onBrowseMozillaAddons()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Abrir Loja Mozilla (AMO)")
                    }

                    OutlinedButton(
                        onClick = onPickLocalXpiFile,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Instalar Arquivo .xpi")
                    }
                }
            }

            // Installed Extensions Section
            item {
                Text(
                    text = "Extensões Instaladas (${installedExtensions.size})",
                    fontWeight = FontWeight.Bold,
                    color = WolfCyan,
                    fontSize = 14.sp
                )
            }

            if (installedExtensions.isEmpty()) {
                item {
                    Text(
                        text = "Nenhuma extensão ativa ainda. Instale o uBlock Origin abaixo com 1 toque.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(installedExtensions, key = { "installed_${it.id}" }) { ext ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(WolfNavyBg)
                            .border(
                                1.dp,
                                if (ext.enabled) WolfCyan.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                RoundedCornerShape(14.dp)
                            )
                            .padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (ext.iconBitmap != null) {
                                Image(
                                    bitmap = ext.iconBitmap.asImageBitmap(),
                                    contentDescription = ext.name,
                                    modifier = Modifier.size(32.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Extension,
                                    contentDescription = null,
                                    tint = WolfCyan,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ext.name}  v${ext.version}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp
                                )
                                if (ext.description.isNotBlank()) {
                                    Text(
                                        text = ext.description,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                            Switch(
                                checked = ext.enabled,
                                onCheckedChange = { onToggleEnabled(ext, it) }
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = ext.allowedInPrivateBrowsing,
                                    onCheckedChange = { onTogglePrivateAllowed(ext, it) }
                                )
                                Text("Permitir em abas privadas", fontSize = 12.sp)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (ext.enabled && ext.browserAction != null) {
                                    TextButton(
                                        onClick = {
                                            onDismiss()
                                            onOpenExtensionPopup(ext)
                                        }
                                    ) {
                                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Painel", fontSize = 12.sp)
                                    }
                                }
                                if (!ext.optionsPageUrl.isNullOrBlank()) {
                                    TextButton(
                                        onClick = {
                                            onOpenExtensionOptions(ext)
                                            onDismiss()
                                        }
                                    ) {
                                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Opções", fontSize = 12.sp)
                                    }
                                }
                                IconButton(onClick = { onUninstallExtension(ext) }) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Remover",
                                        tint = Color(0xFFF87171)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text(
                    text = "Catálogo Curado LibreWolf & Tablets (1 Toque)",
                    fontWeight = FontWeight.Bold,
                    color = ShieldEmerald,
                    fontSize = 14.sp
                )
            }

            items(CuratedExtensionCatalog.entries, key = { "catalog_${it.id}" }) { catalogItem ->
                val alreadyInstalled = catalogItem.id in installedIds
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(WolfSurfaceVariant.copy(alpha = 0.55f))
                        .padding(13.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = catalogItem.name,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = catalogItem.category,
                            fontSize = 11.sp,
                            color = WolfCyan
                        )
                        Text(
                            text = catalogItem.summary,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    if (alreadyInstalled) {
                        Text(
                            text = "Instalada ✓",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ShieldEmerald
                        )
                    } else {
                        Button(
                            enabled = !isInstalling,
                            onClick = {
                                if (catalogItem.isBundledOffline) {
                                    onInstallBundledUblock()
                                } else {
                                    onInstallFromUrl(catalogItem.xpiDownloadUrl)
                                }
                            }
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Instalar", fontSize = 12.sp)
                        }
                    }
                }
            }

            // Direct XPI URL Input
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text(
                    text = "Instalar via URL direta (.xpi)",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = customXpiUrl,
                        onValueChange = { customXpiUrl = it },
                        placeholder = { Text("https://addons.mozilla.org/.../addon.xpi", fontSize = 12.5.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = customXpiUrl.isNotBlank() && !isInstalling,
                        onClick = {
                            onInstallFromUrl(customXpiUrl)
                            customXpiUrl = ""
                        }
                    ) {
                        Text("Baixar")
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
fun ExtensionInstallPromptDialog(prompt: PendingExtensionPrompt) {
    var allowPrivate by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = { prompt.onDecision(false, false) },
        containerColor = WolfSurface,
        title = {
            Text(
                text = "Adicionar ${prompt.extensionName}?",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ID: ${prompt.extensionId} (v${prompt.version})",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (prompt.permissions.isNotEmpty() || prompt.origins.isNotEmpty()) {
                    Text(
                        text = "Permissões solicitadas:",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = WolfCyan
                    )
                    (prompt.permissions + prompt.origins).take(8).forEach { perm ->
                        Text("• $perm", fontSize = 12.5.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowPrivate, onCheckedChange = { allowPrivate = it })
                    Text("Executar também em Abas Privadas", fontSize = 12.5.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = { prompt.onDecision(true, allowPrivate) }) {
                Text("Adicionar Extensão")
            }
        },
        dismissButton = {
            TextButton(onClick = { prompt.onDecision(false, false) }) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun ExtensionPopupDialog(
    popup: ExtensionPopupSession,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = WolfSurface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .width(410.dp)
                .height(540.dp)
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(WolfNavyBg)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Extension,
                            contentDescription = null,
                            tint = WolfCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = popup.extensionName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar popup")
                    }
                }

                GeckoWebViewport(
                    session = popup.session,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}
