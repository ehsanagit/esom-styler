package com.esom.styler

import android.app.Application
import com.esom.styler.data.SettingsStore
import com.esom.styler.data.StyleRepository

class StylerApp : Application() {
    lateinit var repository: StyleRepository
        private set
    lateinit var settings: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        repository = StyleRepository(this)
        settings = SettingsStore(this)
    }
}
