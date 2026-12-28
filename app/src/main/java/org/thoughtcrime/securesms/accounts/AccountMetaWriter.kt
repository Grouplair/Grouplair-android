package org.thoughtcrime.securesms.accounts

import android.app.Application
import android.graphics.Bitmap
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import org.session.libsignal.utilities.Log
import org.session.libsession.utilities.recipients.displayName
import org.thoughtcrime.securesms.auth.AuthAwareComponent
import org.thoughtcrime.securesms.auth.LoggedInState
import org.thoughtcrime.securesms.database.RecipientRepository
import org.thoughtcrime.securesms.database.ThreadDatabase
import org.thoughtcrime.securesms.database.getTotalUnreadCount
import org.thoughtcrime.securesms.notifications.AvatarBitmapCache
import org.thoughtcrime.securesms.util.AvatarUtils
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps this process's account metadata (id, name, unread count, small avatar) in its own `files/`, so the
 * switcher in the main process can show every account without opening their databases.
 */
@Singleton
class AccountMetaWriter @Inject constructor(
    private val application: Application,
    private val recipientRepository: RecipientRepository,
    private val threadDatabase: ThreadDatabase,
    private val avatarUtils: AvatarUtils,
    private val avatarBitmapCache: AvatarBitmapCache,
    @param:org.thoughtcrime.securesms.dependencies.ManagerScope private val scope: kotlinx.coroutines.CoroutineScope,
) : AuthAwareComponent {

    @OptIn(FlowPreview::class)
    override suspend fun doWhileLoggedIn(loggedInState: LoggedInState) {
        val accountId = loggedInState.accountId.hexString
        CurrentProcess.accountKey = keyOf(accountId)
        // One round for the other accounts now that the app is open: unread dots, and their push subscriptions stay fresh
        // (the push server drops those not renewed within 14 days)
        if (CurrentProcess.slot == null) scope.launch { delay(5_000); SlotRounds.runAll(application) }

        combine(
            recipientRepository.observeSelf(),
            threadDatabase.getChangeNotification().map { }.onStart { emit(Unit) },
        ) { self, _ -> self }
            .debounce(2_000)
            .collect { self ->
                runCatching {
                    val name = self.displayName()
                    AccountMeta.write(
                        application.filesDir,
                        AccountMeta(
                            accountId = accountId,
                            name = name,
                            unread = threadDatabase.getTotalUnreadCount(),
                            updatedAt = System.currentTimeMillis(),
                        )
                    )
                    writeAvatar(avatarBitmapCache.get(avatarUtils.getUIDataFromRecipient(self)))
                }.onFailure { Log.w(TAG, "Failed to write account metadata", it) }
            }
    }

    private fun writeAvatar(bitmap: Bitmap) {
        val scaled = Bitmap.createScaledBitmap(bitmap, AVATAR_PX, AVATAR_PX, true)
        val tmp = File(application.filesDir, "${AccountMeta.AVATAR_FILE}.tmp")
        FileOutputStream(tmp).use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        tmp.renameTo(File(application.filesDir, AccountMeta.AVATAR_FILE))
    }

    companion object {
        private const val TAG = "AccountMetaWriter"
        private const val AVATAR_PX = 96

        /** Short per-account key for notification tags: 8 hex chars after the 05 prefix. */
        fun keyOf(accountIdHex: String): String = accountIdHex.removePrefix("05").take(8)
    }
}
