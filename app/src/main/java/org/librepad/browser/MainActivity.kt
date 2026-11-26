package org.librepad.browser

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.ui.focus.FocusRequester
import org.librepad.browser.ui.BrowserScreen
import org.librepad.browser.ui.BrowserViewModel
import org.librepad.browser.ui.theme.LibrePadTheme

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()
    private val omniboxFocusRequester = FocusRequester()

    private var pendingWebFileCallback: ((Array<Uri>?) -> Unit)? = null
    private var pendingPermissionCallback: ((Boolean) -> Unit)? = null

    private val openSingleDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val cb = pendingWebFileCallback
            pendingWebFileCallback = null
            cb?.invoke(if (uri != null) arrayOf(uri) else null)
        }

    private val openMultipleDocumentsLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            val cb = pendingWebFileCallback
            pendingWebFileCallback = null
            cb?.invoke(uris.takeIf { it.isNotEmpty() }?.toTypedArray())
        }

    private val pickLocalXpiLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                viewModel.engine.installExtensionFromContentUri(uri)
            }
        }

    private val requestPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { map ->
            val allGranted = map.values.all { it }
            val cb = pendingPermissionCallback
            pendingPermissionCallback = null
            cb?.invoke(allGranted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val engine = viewModel.engine

        // Wire file upload picker (used by Gemini Web image/PDF upload & standard <input type="file">)
        engine.filePickerLauncher = { mimeTypes, multiple, callback ->
            pendingWebFileCallback = callback
            val safeMimes = if (mimeTypes.isEmpty()) arrayOf("*/*") else mimeTypes
            if (multiple) {
                openMultipleDocumentsLauncher.launch(safeMimes)
            } else {
                openSingleDocumentLauncher.launch(safeMimes)
            }
        }

        // Wire runtime permissions (e.g., microphone for Gemini voice chat)
        engine.androidPermissionLauncher = { permissions, callback ->
            pendingPermissionCallback = callback
            requestPermissionsLauncher.launch(permissions)
        }

        val initialUrl = extractUrlOrQueryFromIntent(intent)
        engine.ensureInitialized(initialUrl)

        setContent {
            LibrePadTheme {
                BrowserScreen(
                    viewModel = viewModel,
                    omniboxFocusRequester = omniboxFocusRequester,
                    onRequestPickLocalXpi = {
                        pickLocalXpiLauncher.launch(
                            arrayOf("application/x-xpinstall", "application/zip", "application/octet-stream", "*/*")
                        )
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val incoming = extractUrlOrQueryFromIntent(intent)
        if (!incoming.isNullOrBlank()) {
            if (intent.action == Intent.ACTION_SEND) {
                // Shared text/URL from another tablet app: open in Gemini AI Split-View!
                viewModel.toggleAiSidebar(true)
                viewModel.sendNativeAiPrompt("Analise o conteúdo compartilhado:\n\n$incoming")
            } else {
                viewModel.engine.createTab(initialUrl = incoming, selectTab = true)
            }
        }
    }

    /**
     * Native Tablet / Convertible / DeX Physical Keyboard Shortcuts:
     * - Ctrl+T: Nova Aba
     * - Ctrl+Shift+P: Nova Aba Privada
     * - Ctrl+W: Fechar Aba Atual
     * - Ctrl+L: Focar Barra de Endereço (Omnibox)
     * - Ctrl+R ou F5: Recarregar Aba
     * - Ctrl+F: Buscar na Página
     * - Ctrl+G: Alternar Painel Split-View Gemini & IA
     * - Ctrl+Tab: Alternar para Próxima Aba
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val ctrl = event.isCtrlPressed
            val shift = event.isShiftPressed
            val engine = viewModel.engine

            when {
                event.keyCode == KeyEvent.KEYCODE_F5 || (ctrl && event.keyCode == KeyEvent.KEYCODE_R) -> {
                    engine.reloadActiveTab()
                    return true
                }
                ctrl && shift && event.keyCode == KeyEvent.KEYCODE_P -> {
                    engine.createTab(isPrivate = true, selectTab = true)
                    return true
                }
                ctrl && event.keyCode == KeyEvent.KEYCODE_T -> {
                    engine.createTab(isPrivate = false, selectTab = true)
                    return true
                }
                ctrl && event.keyCode == KeyEvent.KEYCODE_W -> {
                    engine.getActiveTab()?.id?.let { engine.closeTab(it) }
                    return true
                }
                ctrl && event.keyCode == KeyEvent.KEYCODE_L -> {
                    runCatching { omniboxFocusRequester.requestFocus() }
                    return true
                }
                ctrl && event.keyCode == KeyEvent.KEYCODE_F -> {
                    viewModel.setShowFindBar(!viewModel.showFindBar.value)
                    return true
                }
                ctrl && event.keyCode == KeyEvent.KEYCODE_G -> {
                    viewModel.toggleAiSidebar()
                    return true
                }
                ctrl && event.keyCode == KeyEvent.KEYCODE_TAB -> {
                    val list = engine.tabs.value
                    if (list.size > 1) {
                        val curIdx = list.indexOfFirst { it.id == engine.activeTabId.value }
                        val nextIdx = (curIdx + 1) % list.size
                        engine.selectTab(list[nextIdx].id)
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun extractUrlOrQueryFromIntent(intent: Intent?): String? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        }
    }
}
