package org.thoughtcrime.securesms.grouplair

import android.app.Activity
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/** Website/F-Droid/Huawei builds: no Play, so no in-app updates. */
@Singleton
class NoAppUpdater @Inject constructor() : AppUpdater {
    override fun onResume(activity: Activity, show: (AppUpdateFlow.Banner) -> Unit) = Unit
    override fun startFlexible(activity: Activity) = Unit
    override fun completeUpdate() = Unit
    override fun dismiss() = Unit
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppUpdaterModule {
    @Binds abstract fun bindAppUpdater(updater: NoAppUpdater): AppUpdater
}
