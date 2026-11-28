package org.librepad.browser.engine

import org.librepad.browser.ai.PageContextSnapshot
import org.librepad.browser.privacy.BrowserUrlResolver
import org.mozilla.geckoview.GeckoSession
import java.util.UUID

data class DuckDuckGoAiOverview(
    val query: String = "",
    val summary: String = "",
    val providerBadge: String = "",
    val isLoading: Boolean = false,
    val isCollapsed: Boolean = false,
    val isDismissed: Boolean = false
)

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val session: GeckoSession,
    val url: String = BrowserUrlResolver.HOME_URI,
    val title: String = "Nova Aba",
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val isPrivate: Boolean = false,
    val isDesktopMode: Boolean = true,
    val isSecure: Boolean = true,
    val securityHost: String = "",
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val blockedTrackersCount: Int = 0,
    val pageContext: PageContextSnapshot = PageContextSnapshot(),
    val ddgAiOverview: DuckDuckGoAiOverview? = null,
    val parentTabId: String? = null,
    val isPopupChild: Boolean = false
) {
    val isHomePage: Boolean
        get() = url.equals(BrowserUrlResolver.HOME_URI, ignoreCase = true) || url.isBlank()

    val displayTitle: String
        get() = when {
            isHomePage -> if (isPrivate) "Aba Privada" else "Início LibrePad"
            title.isNotBlank() -> title
            else -> url.removePrefix("https://").removePrefix("http://").substringBefore('/')
                .ifBlank { "Nova Aba" }
        }
}

sealed class WebDialogPrompt {
    data class Alert(
        val title: String,
        val message: String,
        val onDismiss: () -> Unit
    ) : WebDialogPrompt()

    data class Confirm(
        val title: String,
        val message: String,
        val onResult: (Boolean) -> Unit
    ) : WebDialogPrompt()

    data class TextInput(
        val title: String,
        val message: String,
        val defaultValue: String,
        val onResult: (String?) -> Unit
    ) : WebDialogPrompt()

    data class ChoiceSelect(
        val title: String,
        val choices: List<ChoiceOption>,
        val isMultiple: Boolean,
        val onSelectIds: (Array<String>?) -> Unit
    ) : WebDialogPrompt()

    data class ChoiceOption(
        val id: String,
        val label: String,
        val selected: Boolean,
        val disabled: Boolean
    )
}
