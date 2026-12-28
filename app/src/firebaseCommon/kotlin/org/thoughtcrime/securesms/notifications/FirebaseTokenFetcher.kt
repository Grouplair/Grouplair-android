package org.thoughtcrime.securesms.notifications

import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.session.libsession.messaging.notifications.TokenFetcher
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.dependencies.ManagerScope
import org.thoughtcrime.securesms.util.AppVisibilityManager
import org.thoughtcrime.securesms.util.NetworkConnectivity
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseTokenFetcher @Inject constructor(
    @param:dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    connectivity: NetworkConnectivity,
    appVisibilityManager: AppVisibilityManager,
    @ManagerScope scope: CoroutineScope,
): TokenFetcher {
    override val token = MutableStateFlow<String?>(null)

    private val tokenResetRequest = MutableSharedFlow<TokenResetRequest>(extraBufferCapacity = 1)

    /** Grouplair multi-account: the main process shares its FCM token with the account processes via this file. */
    private val sharedTokenFile = org.thoughtcrime.securesms.accounts.AccountSlots.sharedTokenFile(context)
    private val isAccountProcess = org.thoughtcrime.securesms.accounts.CurrentProcess.slot != null

    init {
        if (isAccountProcess) {
            // Firebase only runs in the main process; use its token for this account's subscriptions.
            scope.launch {
                while (true) {
                    runCatching { sharedTokenFile.readText().trim() }.getOrNull()
                        ?.takeIf { it.isNotEmpty() && it != token.value }
                        ?.let { token.value = it }
                    kotlinx.coroutines.delay(60_000)
                }
            }
        } else scope.launch {
            // Listen for different events and try to fetch the token if it doesn't exist.
            merge(
                connectivity.networkAvailable.filter { available -> available },
                appVisibilityManager.isAppVisible,
                tokenResetRequest,
            ).collect {
                if (token.value == null || it == TokenResetRequest) {
                    try {
                        Log.d("FirebaseTokenFetcher", "Fetching Firebase token")
                        onNewToken(FirebaseMessaging.getInstance().token.await())
                    } catch (ec: Throwable) {
                        Log.w("FirebaseTokenFetcher", "Failed to fetch token", ec)
                    }
                }
            }
        }
    }

    override fun onNewToken(token: String) {
        Log.d("FirebaseTokenFetcher", "New FCM token: ${token.take(5)}...")
        this.token.value = token
        if (!isAccountProcess) {
            runCatching {
                sharedTokenFile.parentFile?.mkdirs()
                val tmp = java.io.File(sharedTokenFile.path + ".tmp")
                tmp.writeText(token)
                tmp.renameTo(sharedTokenFile)
            }.onFailure { Log.w("FirebaseTokenFetcher", "Failed to share token", it) }
        }
    }

    override suspend fun resetToken() {
        // The token belongs to the whole app (all accounts); an account process must never delete it.
        if (isAccountProcess) return
        FirebaseMessaging.getInstance().deleteToken().await()

        // We will request a token reset, but we shouldn't wait for it because we could be
        // offline and causing us to wait forever...
        tokenResetRequest.emit(TokenResetRequest)
    }

    private object TokenResetRequest
}