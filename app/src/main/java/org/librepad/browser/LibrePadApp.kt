package org.librepad.browser

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import org.librepad.browser.ai.AiPreferencesRepository
import org.librepad.browser.engine.LibrePadEngine
import org.librepad.browser.privacy.PrivacyPreferencesRepository

class LibrePadApp : Application() {

    lateinit var privacyRepository: PrivacyPreferencesRepository
        private set

    lateinit var aiRepository: AiPreferencesRepository
        private set

    lateinit var engine: LibrePadEngine
        private set

    override fun onCreate() {
        super.onCreate()
        // GeckoView spawns isolated child processes (:tab, :gpu, :extensionProcess).
        // Only initialize repositories and GeckoRuntime in the main browser UI process.
        if (!isMainBrowserProcess()) {
            return
        }

        privacyRepository = PrivacyPreferencesRepository(this)
        aiRepository = AiPreferencesRepository(this)
        engine = LibrePadEngine(
            appContext = applicationContext,
            initialPrivacy = privacyRepository.load()
        )
        // Warm up GeckoRuntime early in Application.onCreate so GeckoThread's Looper/Handler
        // is 100% ready before MainActivity.onResume triggers ProcessLifecycleOwner callbacks.
        engine.warmUpRuntime()
    }

    private fun isMainBrowserProcess(): Boolean {
        val currentProcess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            val pid = Process.myPid()
            val am = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
            am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }
        return currentProcess == null || currentProcess == packageName
    }
}
