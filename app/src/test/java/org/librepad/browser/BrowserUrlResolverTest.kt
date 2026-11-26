package org.librepad.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.librepad.browser.privacy.BrowserUrlResolver
import org.librepad.browser.privacy.SearchEngine

class BrowserUrlResolverTest {

    @Test
    fun `resolves domains internal pages and search queries accurately`() {
        assertEquals(
            "https://gemini.google.com",
            BrowserUrlResolver.resolveInput("gemini.google.com", SearchEngine.DUCKDUCKGO)
        )
        assertEquals(
            "about:config",
            BrowserUrlResolver.resolveInput("about:config", SearchEngine.DUCKDUCKGO)
        )
        assertEquals(
            "http://192.168.1.25:11434",
            BrowserUrlResolver.resolveInput("192.168.1.25:11434", SearchEngine.DUCKDUCKGO)
        )
        assertEquals(
            "https://duckduckgo.com/?q=arquitetura+librewolf+tablets",
            BrowserUrlResolver.resolveInput("arquitetura librewolf tablets", SearchEngine.DUCKDUCKGO)
        )
    }

    @Test
    fun `strips ad trackers while strictly preserving Google OAuth and Gemini query parameters`() {
        val googleOAuthUrl =
            "https://accounts.google.com/o/oauth2/v2/auth?client_id=12345&redirect_uri=https%3A%2F%2Fgemini.google.com%2Fapp&response_type=code&scope=openid+email&state=xyz987&utm_source=ads&fbclid=evil123&gclid=track456"

        val cleaned = BrowserUrlResolver.stripTrackingParameters(googleOAuthUrl)

        assertTrue(cleaned.contains("client_id=12345"))
        assertTrue(cleaned.contains("redirect_uri=https%3A%2F%2Fgemini.google.com%2Fapp"))
        assertTrue(cleaned.contains("state=xyz987"))
        assertFalse(cleaned.contains("utm_source"))
        assertFalse(cleaned.contains("fbclid"))
        assertFalse(cleaned.contains("gclid"))
    }

    @Test
    fun `detects Mozilla XPI extension links accurately`() {
        assertTrue(
            BrowserUrlResolver.isXpiAddonUrl(
                "https://addons.mozilla.org/firefox/downloads/file/5308235/ublock_origin-1.77.2.xpi?src=search"
            )
        )
        assertFalse(BrowserUrlResolver.isXpiAddonUrl("https://addons.mozilla.org/pt-BR/firefox/"))
    }
}
