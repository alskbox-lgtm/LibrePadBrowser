package org.librepad.browser

import android.app.Application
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
        privacyRepository = PrivacyPreferencesRepository(this)
        aiRepository = AiPreferencesRepository(this)
        engine = LibrePadEngine(
            appContext = applicationContext,
            initialPrivacy = privacyRepository.load()
        )
    }
}
