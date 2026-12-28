package org.thoughtcrime.securesms.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import org.session.libsession.messaging.notifications.TokenFetcher
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.util.DateUtils
import javax.inject.Inject

private const val TAG = "FirebasePushNotificationService"

@AndroidEntryPoint
class FirebasePushService : FirebaseMessagingService() {

    @Inject lateinit var pushReceiver: PushReceiver
    @Inject lateinit var handler: PushRegistrationHandler
    @Inject lateinit var tokenFetcher: TokenFetcher
    @Inject lateinit var dateUtils: DateUtils

    override fun onNewToken(token: String) {
        Log.d(TAG, "New FCM token")
        tokenFetcher.onNewToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        Log.d(TAG, "Received a firebase push notification: $message - Priority received: ${message.priority} (Priority expected: ${message.originalPriority}) - Sent time: ${DateUtils.getLocaleFormattedDate(message.sentTime, "HH:mm:ss.SSS")}")
        if (!org.thoughtcrime.securesms.notifications.background.BackgroundSwitch.get(this).isOn) {
            Log.d(TAG, "Background switched off: push ignored, the app fetches when it is opened")
            return
        }
        val data = message.data
        if (!pushReceiver.canDecrypt(data)) {
            // Grouplair multi-account: not for the active account, so it is for one of the others on this
            // phone. Hand it to every account process; the one it belongs to decrypts and processes it.
            val slots = org.thoughtcrime.securesms.accounts.AccountDirectory(
                org.thoughtcrime.securesms.accounts.AccountSlots.realDataDir(this)
            ).list().filter { it.slot != org.thoughtcrime.securesms.accounts.AccountSlots.MAIN && it.isSetUp }
            for (entry in slots) {
                org.thoughtcrime.securesms.accounts.SlotService.start(
                    this, entry.slot, org.thoughtcrime.securesms.accounts.SlotService.ACTION_PUSH, HashMap(data)
                )
            }
            Log.d(TAG, "Push forwarded to ${slots.size} other account(s)")
            return
        }
        pushReceiver.onPushDataReceived(data)
    }
}
