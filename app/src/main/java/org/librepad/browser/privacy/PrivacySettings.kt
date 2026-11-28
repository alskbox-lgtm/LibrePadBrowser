package org.librepad.browser.privacy

import android.content.Context
import android.content.SharedPreferences

enum class DohMode(val geckoTrrMode: Int, val label: String, val description: String) {
    DOH_FIRST(
        geckoTrrMode = 2, // GeckoRuntimeSettings.TRR_MODE_FIRST
        label = "DoH Padrão (Fallback Seguro)",
        description = "Usa DNS-over-HTTPS criptografado por padrão, com fallback caso a rede bloqueie."
    ),
    DOH_STRICT(
        geckoTrrMode = 3, // GeckoRuntimeSettings.TRR_MODE_ONLY
        label = "DoH Estrito (Somente TRR)",
        description = "Nunca usa o DNS da operadora. Máxima privacidade estilo LibreWolf."
    ),
    OFF(
        geckoTrrMode = 5, // GeckoRuntimeSettings.TRR_MODE_OFF
        label = "Desativado (DNS do Sistema)",
        description = "Usa o resolvedor DNS padrão do Android/roteador."
    )
}

enum class DohProvider(val title: String, val uri: String, val subtitle: String) {
    QUAD9(
        title = "Quad9 (Recomendado LibreWolf)",
        uri = "https://dns.quad9.net/dns-query",
        subtitle = "Sem logs, suíço, bloqueio de malware"
    ),
    MULLVAD(
        title = "Mullvad DNS (Adblock)",
        uri = "https://adblock.dns.mullvad.net/dns-query",
        subtitle = "Auditoria independente + bloqueio de rastreadores DNS"
    ),
    CLOUDFLARE(
        title = "Cloudflare (1.1.1.1)",
        uri = "https://mozilla.cloudflare-dns.com/dns-query",
        subtitle = "Baixa latência com endpoint dedicado Mozilla"
    ),
    ADGUARD(
        title = "AdGuard DNS",
        uri = "https://dns.adguard-dns.com/dns-query",
        subtitle = "Filtragem de anúncios e telemetria via DNS"
    ),
    CUSTOM(
        title = "Personalizado",
        uri = "",
        subtitle = "Defina seu próprio endpoint RFC 8484"
    )
}

enum class SearchEngine(val title: String, val searchUrlTemplate: String, val badge: String) {
    DUCKDUCKGO(
        title = "DuckDuckGo (Padrão LibreWolf)",
        searchUrlTemplate = "https://duckduckgo.com/?q=%s",
        badge = "DDG"
    ),
    STARTPAGE(
        title = "Startpage (Resultados Google Privados)",
        searchUrlTemplate = "https://www.startpage.com/do/dsearch?query=%s",
        badge = "SP"
    ),
    BRAVE(
        title = "Brave Search",
        searchUrlTemplate = "https://search.brave.com/search?q=%s",
        badge = "BRV"
    ),
    SEARXNG(
        title = "SearXNG (Meta-busca Livre)",
        searchUrlTemplate = "https://searx.be/search?q=%s",
        badge = "SX"
    ),
    GOOGLE(
        title = "Google Search",
        searchUrlTemplate = "https://www.google.com/search?q=%s",
        badge = "G"
    )
}

data class LibreWolfPrivacyState(
    val blockAllTelemetry: Boolean = true,
    val persistentSessionsEnabled: Boolean = true, // Mantém login Google & Gemini salvos
    val fingerprintingProtectionFpp: Boolean = true,
    val strictResistFingerprintingRfp: Boolean = false, // Opcional: pode afetar Canvas/OAuth se ligado
    val httpsOnlyMode: Boolean = true,
    val globalPrivacyControl: Boolean = true,
    val stripTrackingParams: Boolean = true,
    val rejectCookieBanners: Boolean = true,
    val dohMode: DohMode = DohMode.DOH_FIRST,
    val dohProvider: DohProvider = DohProvider.QUAD9,
    val customDohUri: String = "https://dns.quad9.net/dns-query",
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val defaultDesktopModeOnTablets: Boolean = true,
    val duckDuckGoAiMode: Boolean = true
) {
    val effectiveDohUri: String
        get() = if (dohProvider == DohProvider.CUSTOM) {
            customDohUri.trim().ifBlank { DohProvider.QUAD9.uri }
        } else {
            dohProvider.uri
        }
}

class PrivacyPreferencesRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("librepad_privacy_prefs", Context.MODE_PRIVATE)

    fun load(): LibreWolfPrivacyState {
        val dohModeName = prefs.getString("doh_mode", DohMode.DOH_FIRST.name) ?: DohMode.DOH_FIRST.name
        val dohProviderName = prefs.getString("doh_provider", DohProvider.QUAD9.name) ?: DohProvider.QUAD9.name
        val searchName = prefs.getString("search_engine", SearchEngine.DUCKDUCKGO.name) ?: SearchEngine.DUCKDUCKGO.name

        return LibreWolfPrivacyState(
            blockAllTelemetry = prefs.getBoolean("block_telemetry", true),
            persistentSessionsEnabled = prefs.getBoolean("persistent_sessions", true),
            fingerprintingProtectionFpp = prefs.getBoolean("fpp_enabled", true),
            strictResistFingerprintingRfp = prefs.getBoolean("strict_rfp", false),
            httpsOnlyMode = prefs.getBoolean("https_only", true),
            globalPrivacyControl = prefs.getBoolean("gpc_enabled", true),
            stripTrackingParams = prefs.getBoolean("strip_tracking", true),
            rejectCookieBanners = prefs.getBoolean("reject_banners", true),
            dohMode = runCatching { DohMode.valueOf(dohModeName) }.getOrDefault(DohMode.DOH_FIRST),
            dohProvider = runCatching { DohProvider.valueOf(dohProviderName) }.getOrDefault(DohProvider.QUAD9),
            customDohUri = prefs.getString("custom_doh_uri", DohProvider.QUAD9.uri) ?: DohProvider.QUAD9.uri,
            searchEngine = runCatching { SearchEngine.valueOf(searchName) }.getOrDefault(SearchEngine.DUCKDUCKGO),
            defaultDesktopModeOnTablets = prefs.getBoolean("desktop_on_tablets", true),
            duckDuckGoAiMode = prefs.getBoolean("ddg_ai_mode", true)
        )
    }

    fun save(state: LibreWolfPrivacyState) {
        prefs.edit()
            .putBoolean("block_telemetry", state.blockAllTelemetry)
            .putBoolean("persistent_sessions", state.persistentSessionsEnabled)
            .putBoolean("fpp_enabled", state.fingerprintingProtectionFpp)
            .putBoolean("strict_rfp", state.strictResistFingerprintingRfp)
            .putBoolean("https_only", state.httpsOnlyMode)
            .putBoolean("gpc_enabled", state.globalPrivacyControl)
            .putBoolean("strip_tracking", state.stripTrackingParams)
            .putBoolean("reject_banners", state.rejectCookieBanners)
            .putString("doh_mode", state.dohMode.name)
            .putString("doh_provider", state.dohProvider.name)
            .putString("custom_doh_uri", state.customDohUri)
            .putString("search_engine", state.searchEngine.name)
            .putBoolean("desktop_on_tablets", state.defaultDesktopModeOnTablets)
            .putBoolean("ddg_ai_mode", state.duckDuckGoAiMode)
            .apply()
    }
}
