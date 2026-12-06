package com.mossich.player

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Application entry point.
 *
 * Hilt entry point (`@HiltAndroidApp`): creates the app-wide dependency
 * graph. The database, preferences, repositories and `PlaybackController`
 * are Hilt-managed singletons (see `di/` and the `@Singleton` / `@Inject`
 * annotations of each class), so they are injected by constructor or field
 * instead of being requested from this class.
 *
 * This class holds no state.
 */
@HiltAndroidApp
class MossichhApp : Application() {

    override fun onCreate() {
        super.onCreate()
    }
}