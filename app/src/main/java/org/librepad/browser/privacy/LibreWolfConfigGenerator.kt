package org.librepad.browser.privacy

import java.io.File

/**
 * Generates an authentic GeckoView YAML configuration file (`librewolf-gecko-config.yaml`)
 * modeled directly on LibreWolf's `librewolf.cfg`, adapted for:
 *  1. Complete zero-telemetry, anti-speculative connection, and tracking hardening.
 *  2. Encrypted DNS-over-HTTPS (TRR).
 *  3. Seamless persistent Google OAuth (`accounts.google.com`), Passkeys/WebAuthn, and
 *     Google Gemini (`gemini.google.com`) compatibility via Total Cookie Protection (dFPI)
 *     and Fingerprinting Protection (FPP).
 */
object LibreWolfConfigGenerator {

    fun buildPrefsMap(state: LibreWolfPrivacyState): LinkedHashMap<String, Any> {
        val prefs = LinkedHashMap<String, Any>()

        // 1. Zero Telemetry & Zero Data Reporting (Core LibreWolf Architecture)
        if (state.blockAllTelemetry) {
            prefs["datareporting.healthreport.uploadEnabled"] = false
            prefs["datareporting.policy.dataSubmissionEnabled"] = false
            prefs["toolkit.telemetry.enabled"] = false
            prefs["toolkit.telemetry.unified"] = false
            prefs["toolkit.telemetry.archive.enabled"] = false
            prefs["toolkit.telemetry.server"] = "data:,"
            prefs["toolkit.telemetry.newProfilePing.enabled"] = false
            prefs["toolkit.telemetry.shutdownPingSender.enabled"] = false
            prefs["toolkit.telemetry.updatePing.enabled"] = false
            prefs["toolkit.telemetry.bhrPing.enabled"] = false
            prefs["toolkit.telemetry.firstShutdownPing.enabled"] = false
            prefs["toolkit.coverage.opt-out"] = true
            prefs["toolkit.coverage.endpoint.base"] = ""
            prefs["app.shield.optoutstudies.enabled"] = false
            prefs["app.normandy.enabled"] = false
            prefs["app.normandy.api_url"] = ""
            prefs["beacon.enabled"] = false
            prefs["browser.ping-centre.telemetry"] = false
            prefs["browser.safebrowsing.downloads.remote.enabled"] = false
            prefs["network.captive-portal-service.enabled"] = false
            prefs["network.connectivity-service.enabled"] = false
        }

        // 2. Speculative Network & Referer Hardening (LibreWolf Network Hygiene)
        prefs["network.prefetch-next"] = false
        prefs["network.dns.disablePrefetch"] = true
        prefs["network.dns.disablePrefetchFromHTTPS"] = true
        prefs["network.predictor.enabled"] = false
        prefs["network.http.speculative-parallel-limit"] = 0
        prefs["network.http.referer.XOriginTrimmingPolicy"] = 2 // Send origin-only cross-site without breaking OAuth

        // 3. Session & Cookie Persistence (User Choice: Keep Google & Gemini Logged In!)
        // CookieBehavior = 5 enables Total Cookie Protection (dFPI): isolates 3rd-party trackers per site
        // while keeping 1st-party sessions (Google Account, Gemini, GitHub, etc.) intact across restarts.
        prefs["network.cookie.cookieBehavior"] = 5
        prefs["network.cookie.lifetimePolicy"] = 0
        prefs["privacy.sanitize.sanitizeOnShutdown"] = !state.persistentSessionsEnabled
        prefs["privacy.clearOnShutdown.cookies"] = !state.persistentSessionsEnabled
        prefs["privacy.clearOnShutdown.sessions"] = !state.persistentSessionsEnabled
        prefs["privacy.clearOnShutdown.offlineApps"] = !state.persistentSessionsEnabled
        prefs["dom.storage.enabled"] = true

        // 4. Fingerprinting Defense balanced for Gemini Web & Tablet Layouts
        prefs["privacy.fingerprintingProtection"] = state.fingerprintingProtectionFpp
        prefs["privacy.fingerprintingProtection.pbmode"] = true
        prefs["privacy.resistFingerprinting"] = state.strictResistFingerprintingRfp
        // Keep WebGL active unless strict RFP is explicitly requested, as Gemini Web & modern tablet canvas tools use it
        prefs["webgl.disabled"] = state.strictResistFingerprintingRfp
        prefs["privacy.globalprivacycontrol.enabled"] = state.globalPrivacyControl
        prefs["privacy.globalprivacycontrol.functionality.enabled"] = state.globalPrivacyControl
        prefs["privacy.query_stripping.enabled"] = state.stripTrackingParams
        prefs["privacy.query_stripping.enabled.pbmode"] = state.stripTrackingParams

        // 5. Google OAuth, Passkeys (WebAuthn/FIDO2), and Popup Window Compatibility
        prefs["security.webauth.webauthn"] = true
        prefs["security.webauth.webauthn_enable_softtoken"] = true
        prefs["security.webauth.webauthn_enable_usbtoken"] = true
        prefs["security.webauth.webauthn_enable_android_fido2"] = true
        prefs["dom.disable_window_open_feature.close"] = false

        // 6. HTTPS-Only & DNS-over-HTTPS (TRR)
        prefs["dom.security.https_only_mode"] = state.httpsOnlyMode
        prefs["dom.security.https_only_mode_ever_enabled"] = state.httpsOnlyMode
        prefs["network.trr.mode"] = state.dohMode.geckoTrrMode
        if (state.dohMode != DohMode.OFF) {
            prefs["network.trr.uri"] = state.effectiveDohUri
            prefs["network.trr.custom_uri"] = state.effectiveDohUri
        }

        // 7. WebExtensions & Add-ons Support (uBlock Origin + AMO + Custom XPI)
        prefs["extensions.webextensions.Remote"] = true
        prefs["xpinstall.enabled"] = true
        prefs["extensions.getAddons.cache.enabled"] = false // LibreWolf: prevent AMO telemetry ping

        // 8. Tablet Smoothness & Stylus / Touch Precision
        prefs["apz.allow_zooming"] = true
        prefs["layout.css.devPixelsPerPx"] = "-1.0"

        return prefs
    }

    fun generateYamlContent(state: LibreWolfPrivacyState): String {
        val prefs = buildPrefsMap(state)
        val sb = StringBuilder()
        sb.appendLine("# LibrePad GeckoView Configuration — Based on LibreWolf Architecture")
        sb.appendLine("# Generated automatically; edit settings via LibreWolf Shield in the toolbar or about:config.")
        sb.appendLine("prefs:")
        for ((key, value) in prefs) {
            val formattedValue = when (value) {
                is String -> "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""
                is Boolean, is Int, is Long, is Double -> value.toString()
                else -> "\"$value\""
            }
            sb.appendLine("  $key: $formattedValue")
        }
        return sb.toString()
    }

    fun writeConfigFile(directory: File, state: LibreWolfPrivacyState): File {
        if (!directory.exists()) {
            directory.mkdirs()
        }
        val configFile = File(directory, "librewolf-geckoview-config.yaml")
        configFile.writeText(generateYamlContent(state), Charsets.UTF_8)
        return configFile
    }
}
