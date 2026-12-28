package org.thoughtcrime.securesms.grouplair.bot

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import network.loki.messenger.R
import org.session.libsession.database.StorageProtocol
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.accounts.AccountNotifications
import org.thoughtcrime.securesms.accounts.AccountSwitchActivity
import org.thoughtcrime.securesms.accounts.CurrentProcess
import org.thoughtcrime.securesms.grouplair.GrouplairProtocol
import org.thoughtcrime.securesms.home.HomeActivity
import org.thoughtcrime.securesms.notifications.NotificationChannelManager
import org.thoughtcrime.securesms.notifications.NotificationId
import org.thoughtcrime.securesms.notifications.NotificationPreferences
import org.thoughtcrime.securesms.notifications.NotificationPrivacy
import org.thoughtcrime.securesms.preferences.PreferenceStorage
import javax.inject.Inject
import javax.inject.Singleton

/** "Something waits for you in <group>": sent by the bot (serverson src/app-notify.js) to admins who use these screens. */
data class BotEvent(val group: String, val name: String, val open: Int, val kind: String, val asAccount: Boolean) {
    companion object {
        private val GROUP_ID = Regex("03[0-9a-f]{64}")

        /** null for anything that is not a notice we know. */
        fun parse(text: String): BotEvent? {
            val o = runCatching { Json.parseToJsonElement(text.removePrefix(GrouplairProtocol.MARKER)) as? JsonObject }.getOrNull() ?: return null
            if (o.text("event") != "inbox" || !GROUP_ID.matches(o.text("group")) || o.int("open") < 1) return null
            return BotEvent(o.text("group"), o.text("name").take(100), o.int("open"), o.text("kind"), o.bool("owner"))
        }
    }
}

@Singleton
class BotEventNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val channels: NotificationChannelManager,
    private val prefs: PreferenceStorage,
    private val storage: StorageProtocol,
) {
    fun handle(text: String) {
        val event = BotEvent.parse(text) ?: return
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && android.os.Build.VERSION.SDK_INT >= 33) return
        val private = prefs[NotificationPreferences.PRIVACY] == NotificationPrivacy.ShowNoNameOrContent
        val message = when {
            private -> context.getString(R.string.grouplair_bot_notice_private)
            event.open > 1 -> context.getString(R.string.grouplair_bot_notice_more, event.open, event.name)
            event.kind == "join_request" -> context.getString(R.string.grouplair_bot_notice_join, event.name)
            event.kind == "report" -> context.getString(R.string.grouplair_bot_notice_report, event.name)
            else -> context.getString(R.string.grouplair_bot_notice_other, event.name)
        }
        val slot = CurrentProcess.slot
        val open = if (slot != null) AccountSwitchActivity.pendingIntent(context, slot, storage.getUserPublicKey().orEmpty(), null)
        else PendingIntent.getActivities(context, event.group.hashCode(), arrayOf(
            HomeActivity.createIntent(context, isFromOnboarding = false, isNewAccount = false),
            BotAdminActivity.intent(context, event.group, event.asAccount, inbox = true)), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, channels.getNotificationChannelId(NotificationChannelManager.ChannelDescription.BOT_INBOX))
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.textsecure_primary))
            .setContentTitle(context.getString(R.string.grouplair_bot_inbox))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(tag(event.group), NotificationId.BOT_INBOX, n)
        } catch (e: SecurityException) {
            Log.w("BotEventNotifier", "no permission to notify", e)
        }
    }

    /** The inbox of this group is open: nothing left to point at. */
    fun clear(groupId: String) = NotificationManagerCompat.from(context).cancel(tag(groupId), NotificationId.BOT_INBOX)

    private fun tag(groupId: String) = AccountNotifications.messageTag("bot-$groupId")
}
