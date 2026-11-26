package org.librepad.browser.privacy

import java.net.URLEncoder

object BrowserUrlResolver {

    const val HOME_URI = "librepad://home"
    const val GEMINI_WEB_URI = "https://gemini.google.com/app"
    const val GOOGLE_ACCOUNT_URI = "https://accounts.google.com/"
    const val AMO_EXTENSIONS_URI = "https://addons.mozilla.org/pt-BR/firefox/extensions/"

    private val TRACKING_QUERY_PARAMS = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "utm_id",
        "fbclid", "gclid", "dclid", "msclkid", "mc_eid", "yclid", "twclid", "igshid", "igsh",
        "_hsenc", "_hsmi", "vero_id", "oly_enc_id", "oly_anon_id"
    )

    private val INTERNAL_SCHEMES = setOf(
        "about:", "librepad:", "moz-extension:", "resource:", "data:", "blob:", "file:", "view-source:"
    )

    fun resolveInput(rawInput: String, searchEngine: SearchEngine, stripTracking: Boolean = true): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || trimmed.equals(HOME_URI, ignoreCase = true)) {
            return HOME_URI
        }

        if (INTERNAL_SCHEMES.any { trimmed.startsWith(it, ignoreCase = true) }) {
            return trimmed
        }

        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return if (stripTracking) stripTrackingParameters(trimmed) else trimmed
        }

        // Check if input looks like a domain, localhost, or IP address rather than a search query
        if (!trimmed.contains(' ') && looksLikeHostOrPath(trimmed)) {
            val scheme = if (isLocalNetworkHost(trimmed)) "http://" else "https://"
            val normalized = "$scheme$trimmed"
            return if (stripTracking) stripTrackingParameters(normalized) else normalized
        }

        val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
        return String.format(searchEngine.searchUrlTemplate, encoded)
    }

    fun isXpiAddonUrl(url: String): Boolean {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        return clean.endsWith(".xpi") &&
            (url.startsWith("https://", ignoreCase = true) || url.startsWith("file://", ignoreCase = true))
    }

    /**
     * Strips known ad/analytics tracking parameters (`utm_*`, `fbclid`, `gclid`, etc.)
     * while strictly preserving OAuth/SSO parameters (`code`, `state`, `client_id`,
     * `redirect_uri`, `continue`, `authuser`, `hd`, `scope`) so Google Login & Gemini never break.
     */
    fun stripTrackingParameters(url: String): String {
        val fragmentPart = if (url.contains('#')) "#" + url.substringAfter('#') else ""
        val beforeFragment = url.substringBefore('#')
        if (!beforeFragment.contains('?')) return url

        val basePart = beforeFragment.substringBefore('?')
        val rawQuery = beforeFragment.substringAfter('?')
        if (rawQuery.isBlank()) return url

        val pairs = rawQuery.split('&')
        val filtered = pairs.filter { param ->
            val key = param.substringBefore('=').lowercase()
            key !in TRACKING_QUERY_PARAMS
        }

        if (filtered.size == pairs.size) {
            return url
        }

        return if (filtered.isEmpty()) {
            "$basePart$fragmentPart"
        } else {
            "$basePart?${filtered.joinToString("&")}$fragmentPart"
        }
    }

    private fun looksLikeHostOrPath(input: String): Boolean {
        val hostPart = input.substringBefore('/').substringBefore(':').lowercase()
        if (hostPart == "localhost") return true
        if (hostPart.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))) return true
        if (hostPart.contains('.') && !hostPart.startsWith('.') && !hostPart.endsWith('.')) {
            val tld = hostPart.substringAfterLast('.')
            return tld.length in 2..18 && tld.all { it.isLetterOrDigit() || it == '-' }
        }
        return false
    }

    private fun isLocalNetworkHost(input: String): Boolean {
        val host = input.substringBefore('/').substringBefore(':').lowercase()
        return host == "localhost" ||
            host.startsWith("127.") ||
            host.startsWith("192.168.") ||
            host.startsWith("10.")
    }
}
