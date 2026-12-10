package com.mosich.player.di

import android.content.Context
import com.mosich.player.core.database.AppDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for what cannot be annotated with `@Inject`: the Room
 * database (built with a builder).
 *
 * The remaining classes (repositories, preferences, PlaybackController)
 * are `@Singleton` with `@Inject constructor` and need no module.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        AppDatabase.build(context)
}