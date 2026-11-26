package org.librepad.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.librepad.browser.privacy.DohMode
import org.librepad.browser.privacy.DohProvider
import org.librepad.browser.privacy.LibreWolfConfigGenerator
import org.librepad.browser.privacy.LibreWolfPrivacyState

class LibreWolfConfigGeneratorTest {

    @Test
    fun `default config disables all telemetry while keeping Google and Gemini sessions persistent`() {
        val defaultState = LibreWolfPrivacyState()
        val prefs = LibreWolfConfigGenerator.buildPrefsMap(defaultState)

        // LibreWolf zero-telemetry invariants
        assertEquals(false, prefs["toolkit.telemetry.enabled"])
        assertEquals(false, prefs["datareporting.healthreport.uploadEnabled"])
        assertEquals(false, prefs["app.shield.optoutstudies.enabled"])
        assertEquals(false, prefs["app.normandy.enabled"])
        assertEquals(false, prefs["network.prefetch-next"])
        assertEquals(0, prefs["network.http.speculative-parallel-limit"])

        // Persistent Google/Gemini login + Total Cookie Protection (dFPI = 5)
        assertEquals(5, prefs["network.cookie.cookieBehavior"])
        assertEquals(false, prefs["privacy.sanitize.sanitizeOnShutdown"])
        assertEquals(false, prefs["privacy.clearOnShutdown.cookies"])
        assertEquals(false, prefs["privacy.clearOnShutdown.sessions"])

        // Modern FPP enabled + WebGL & Passkeys enabled for Gemini Web compatibility
        assertEquals(true, prefs["privacy.fingerprintingProtection"])
        assertEquals(false, prefs["privacy.resistFingerprinting"])
        assertEquals(false, prefs["webgl.disabled"])
        assertEquals(true, prefs["security.webauth.webauthn_enable_android_fido2"])
    }

    @Test
    fun `doh configuration maps provider URI and TRR mode into YAML output`() {
        val state = LibreWolfPrivacyState(
            dohMode = DohMode.DOH_STRICT,
            dohProvider = DohProvider.MULLVAD
        )
        val yaml = LibreWolfConfigGenerator.generateYamlContent(state)

        assertTrue(yaml.startsWith("# LibrePad GeckoView Configuration"))
        assertTrue(yaml.contains("prefs:"))
        assertTrue(yaml.contains("network.trr.mode: 3"))
        assertTrue(yaml.contains("network.trr.uri: \"https://adblock.dns.mullvad.net/dns-query\""))
    }

    @Test
    fun `disabling persistent sessions enables shutdown cookie clearing`() {
        val ephemeralState = LibreWolfPrivacyState(persistentSessionsEnabled = false)
        val prefs = LibreWolfConfigGenerator.buildPrefsMap(ephemeralState)

        assertEquals(true, prefs["privacy.sanitize.sanitizeOnShutdown"])
        assertEquals(true, prefs["privacy.clearOnShutdown.cookies"])
        assertFalse(ephemeralState.persistentSessionsEnabled)
    }
}
