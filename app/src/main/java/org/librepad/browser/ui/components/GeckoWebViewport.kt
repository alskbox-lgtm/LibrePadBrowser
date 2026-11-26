package org.librepad.browser.ui.components

import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * Lifecycle-safe wrapper around Mozilla's [GeckoView] that cleanly switches [GeckoSession]
 * instances across tab changes, tablet split-view toggles, and extension popups without
 * triggering "Session already acquired" exceptions.
 */
@Composable
fun GeckoWebViewport(
    session: GeckoSession,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val geckoView = remember(context) {
        GeckoView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            isFocusable = true
            isFocusableInTouchMode = true
        }
    }

    DisposableEffect(geckoView, session) {
        if (geckoView.session !== session) {
            geckoView.releaseSession()
            geckoView.setSession(session)
        }
        onDispose {
            if (geckoView.session === session) {
                geckoView.releaseSession()
            }
        }
    }

    AndroidView(
        factory = { geckoView },
        modifier = modifier,
        update = { view ->
            if (view.session !== session) {
                view.releaseSession()
                view.setSession(session)
            }
        }
    )
}
