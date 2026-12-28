package org.thoughtcrime.securesms.grouplair

import android.app.Activity
import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.session.libsignal.utilities.Log
import javax.inject.Inject
import javax.inject.Singleton

/** Google Play in-app updates (2026-11-29): flexible normally, immediate at priority >= 4. */
@Singleton
class PlayAppUpdater @Inject constructor(@ApplicationContext context: Context) : AppUpdater {
    private val manager = AppUpdateManagerFactory.create(context)
    private val flow = AppUpdateFlow()
    private var checkedThisStart = false
    private var lastInfo: AppUpdateInfo? = null
    private var show: ((AppUpdateFlow.Banner) -> Unit)? = null

    private val listener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADING -> flow.onDownloading()
            InstallStatus.DOWNLOADED -> flow.onDownloaded()
            else -> return@InstallStateUpdatedListener
        }
        show?.invoke(flow.banner)
    }

    init { manager.registerListener(listener) }

    override fun onResume(activity: Activity, show: (AppUpdateFlow.Banner) -> Unit) {
        this.show = show
        manager.appUpdateInfo.addOnSuccessListener { info ->
            lastInfo = info
            when {
                info.installStatus() == InstallStatus.DOWNLOADED -> { flow.onDownloaded(); show(flow.banner) }
                // A forced update that was interrupted: resume it
                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS -> startImmediate(activity, info)
                checkedThisStart -> show(flow.banner)
                else -> {
                    checkedThisStart = true
                    val mode = flow.onInfo(
                        available = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE,
                        priority = info.updatePriority(),
                        flexibleAllowed = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE),
                        immediateAllowed = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE),
                    )
                    if (mode == UpdateMode.IMMEDIATE) startImmediate(activity, info) else show(flow.banner)
                }
            }
        }.addOnFailureListener { Log.w(TAG, "No update info (not installed from Play?)", it) }
    }

    private fun startImmediate(activity: Activity, info: AppUpdateInfo) {
        runCatching { manager.startUpdateFlow(info, activity, AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()) }
            .onFailure { Log.w(TAG, "Immediate update failed to start", it) }
    }

    override fun startFlexible(activity: Activity) {
        val info = lastInfo ?: return
        runCatching { manager.startUpdateFlow(info, activity, AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build()) }
            .onFailure { Log.w(TAG, "Flexible update failed to start", it) }
    }

    override fun completeUpdate() { manager.completeUpdate() }

    override fun dismiss() {
        flow.dismiss()
        show?.invoke(flow.banner)
    }

    companion object { private const val TAG = "PlayAppUpdater" }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AppUpdaterModule {
    @Binds abstract fun bindAppUpdater(updater: PlayAppUpdater): AppUpdater
}
