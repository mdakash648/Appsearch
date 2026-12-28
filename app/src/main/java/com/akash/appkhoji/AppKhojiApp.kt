package com.akash.appkhoji

import android.app.Application
import com.akash.appkhoji.data.AppContainer

/**
 * Application entry point for AppKhoji.
 * Holds the manual dependency injection container.
 */
class AppKhojiApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
