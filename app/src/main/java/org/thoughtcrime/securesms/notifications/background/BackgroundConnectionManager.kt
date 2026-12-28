package org.thoughtcrime.securesms.notifications.background

import android.app.Application
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.thoughtcrime.securesms.auth.AuthAwareComponent
import org.thoughtcrime.securesms.auth.LoggedInState
import org.thoughtcrime.securesms.preferences.PreferenceStorage
import org.thoughtcrime.securesms.util.AppVisibilityManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Starts [BackgroundConnectionService] while logged in and the setting is on, stops it otherwise.
 * Android only lets us start a foreground service from the foreground (or right after boot), so
 * we (re)try whenever the app becomes visible.
 */
@Singleton
class BackgroundConnectionManager @Inject constructor(
    private val application: Application,
    private val prefs: PreferenceStorage,
    private val appVisibilityManager: AppVisibilityManager,
) : AuthAwareComponent {

    override suspend fun doWhileLoggedIn(loggedInState: LoggedInState) = coroutineScope {
        // Inactive accounts (own process) are kept alive by the main process's service instead.
        if (org.thoughtcrime.securesms.accounts.CurrentProcess.slot != null) return@coroutineScope
        val switch = BackgroundSwitch.get(application)
        switch.adoptOldSetting(prefs[BackgroundConnectionSettings.ENABLED])
        combine(
            switch.state,
            appVisibilityManager.isAppVisible,
        ) { enabled, visible -> enabled to visible }
            .distinctUntilChanged()
            .collect { (enabled, visible) ->
                when {
                    !enabled -> BackgroundConnectionService.stop(application)
                    // First emission covers app start (incl. boot); later ones the app coming to front.
                    visible || !started -> BackgroundConnectionService.start(application)
                }
                started = true
            }
    }

    private var started = false

    override fun onLoggedOut() {
        if (org.thoughtcrime.securesms.accounts.CurrentProcess.slot != null) return
        started = false
        BackgroundConnectionService.stop(application)
    }
}
