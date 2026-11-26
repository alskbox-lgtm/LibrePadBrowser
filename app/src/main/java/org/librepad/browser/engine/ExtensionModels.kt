package org.librepad.browser.engine

import android.graphics.Bitmap
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension

data class InstalledExtensionUi(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val enabled: Boolean,
    val allowedInPrivateBrowsing: Boolean,
    val optionsPageUrl: String?,
    val isBuiltInBridge: Boolean,
    val badgeText: String = "",
    val iconBitmap: Bitmap? = null,
    val rawExtension: WebExtension,
    val browserAction: WebExtension.Action? = null
)

data class PendingExtensionPrompt(
    val extensionName: String,
    val extensionId: String,
    val version: String,
    val permissions: List<String>,
    val origins: List<String>,
    val onDecision: (allowInstall: Boolean, allowInPrivate: Boolean) -> Unit
)

data class ExtensionPopupSession(
    val extensionName: String,
    val session: GeckoSession
)

data class CuratedExtensionEntry(
    val id: String,
    val name: String,
    val category: String,
    val summary: String,
    val xpiDownloadUrl: String,
    val isBundledOffline: Boolean = false
)

object CuratedExtensionCatalog {
    const val UBLOCK_ORIGIN_ID = "uBlock0@raymondhill.net"
    const val INTERNAL_BRIDGE_ID = "bridge@librepad.browser"

    val entries: List<CuratedExtensionEntry> = listOf(
        CuratedExtensionEntry(
            id = UBLOCK_ORIGIN_ID,
            name = "uBlock Origin",
            category = "Padrão LibreWolf • Bloqueador",
            summary = "Bloqueador de anúncios, rastreadores e malware de alta eficiência (pré-instalado offline no LibrePad).",
            xpiDownloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi",
            isBundledOffline = true
        ),
        CuratedExtensionEntry(
            id = "addon@darkreader.org",
            name = "Dark Reader",
            category = "Conforto em Tablets",
            summary = "Modo escuro inteligente e ajustável para todas as páginas web em telas grandes OLED/LCD.",
            xpiDownloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/darkreader/latest.xpi"
        ),
        CuratedExtensionEntry(
            id = "{446900e4-71c2-419f-a6a7-df9c091e268b}",
            name = "Bitwarden Gerenciador de Senhas",
            category = "Segurança",
            summary = "Cofre de senhas e passkeys open-source criptografado de ponta a ponta.",
            xpiDownloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/bitwarden-password-manager/latest.xpi"
        ),
        CuratedExtensionEntry(
            id = "jid1-MnnxcxisBPnSXQ@jetpack",
            name = "Privacy Badger",
            category = "Anti-Rastreamento EFF",
            summary = "Aprende automaticamente a bloquear rastreadores invisíveis da Electronic Frontier Foundation.",
            xpiDownloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/privacy-badger17/latest.xpi"
        ),
        CuratedExtensionEntry(
            id = "gdpr@cavi.au.dk",
            name = "Consent-O-Matic",
            category = "Privacidade",
            summary = "Preenche e recusa automaticamente popups irritantes de consentimento de cookies GDPR/LGPD.",
            xpiDownloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/consent-o-matic/latest.xpi"
        ),
        CuratedExtensionEntry(
            id = "jid1-BoFifL9Vbdl2zQ@jetpack",
            name = "Decentraleyes",
            category = "Arquitetura LibreWolf",
            summary = "Emula CDNs comuns localmente para impedir que redes de entrega rastreiem sua navegação.",
            xpiDownloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/decentraleyes/latest.xpi"
        ),
        CuratedExtensionEntry(
            id = "sponsorBlocker@ajay.app",
            name = "SponsorBlock para YouTube",
            category = "Mídia",
            summary = "Pula segmentos patrocinados em vídeos automaticamente.",
            xpiDownloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/sponsorblock/latest.xpi"
        ),
        CuratedExtensionEntry(
            id = "{aecec67f-0d10-4fa7-b7c7-609a2db280cf}",
            name = "Violentmonkey",
            category = "Userscripts",
            summary = "Gerenciador open-source de userscripts para personalizar qualquer site no tablet.",
            xpiDownloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/violentmonkey/latest.xpi"
        )
    )
}
