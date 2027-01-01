package org.thoughtcrime.securesms.accounts

import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.widget.Toast
import androidx.core.app.TaskStackBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import network.loki.messenger.R
import org.session.libsession.utilities.Address
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.conversation.v2.ConversationActivityV2

/**
 * Switches the active account. Runs in its own `:switch` process (see the manifest) because it has to kill the
 * main process and the target account's process before it swaps their folders.
 *
 * Deliberately not a Hilt entry point and touches no account storage: the Application in this process still
 * initialises, but [org.thoughtcrime.securesms.ApplicationContext] skips the switch wait here.
 */
class AccountSwitchActivity : Activity() {

    private val scope: CoroutineScope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { perform() }.onFailure { Log.e(TAG, "Switch failed", it) }.getOrDefault(false) }
            if (!ok) {
                Toast.makeText(applicationContext, R.string.sucsession_account_switch_failed, Toast.LENGTH_LONG).show()
                openApp(null)
            }
            finish()
            // Never keep this process around: it must not hold anything of any account.
            window.decorView.postDelayed({ Process.killProcess(Process.myPid()) }, 500)
        }
    }

    private suspend fun perform(): Boolean {
        val dataDir = AccountSlots.realDataDir(this)
        val directory = AccountDirectory(dataDir)
        val switcher = AccountSwitcher(dataDir)
        val threadAddress = intent.getStringExtra(EXTRA_THREAD_ADDRESS)
        val accountId = intent.getStringExtra(EXTRA_ACCOUNT_ID)

        val cancelAdd = intent.getBooleanExtra(EXTRA_CANCEL_ADD, false)
        val returnFile = java.io.File(AccountSlots.accountsDir(dataDir), RETURN_TO_FILE)
        val target: String = when {
            cancelAdd -> directory.returnSlotForCancelledAdd(returnFile.takeIf { it.isFile }?.readText()?.trim())
                ?: return false
            intent.getBooleanExtra(EXTRA_ADD, false) -> {
                // Remember where we came from, so the new-account screen can go back there
                AccountMeta.read(dataDir)?.accountId?.let { id ->
                    returnFile.parentFile?.mkdirs(); returnFile.writeText(id)
                }
                switcher.createEmptySlot() ?: return false
            }
            accountId != null -> directory.findSlot(accountId) ?: return false // Removed meanwhile.
            else -> intent.getStringExtra(EXTRA_SLOT) ?: return false
        }
        if (target == AccountSlots.MAIN) {
            // Already the active account (e.g. a notification posted before a switch): just open it.
            withContext(Dispatchers.Main) { openApp(threadAddress) }
            return true
        }
        require(target in AccountSlots.SLOTS)

        val outgoingKey = AccountMeta.read(dataDir)?.accountId?.let(AccountMetaWriter::keyOf)

        switcher.acquireLock()
        try {
            if (!AppProcesses.killAndWait(this, listOf(null, target))) {
                Log.w(TAG, "Processes did not stop, not switching")
                return false
            }
            try {
                switcher.switchTo(target)
            } catch (e: Exception) {
                Log.e(TAG, "Switch interrupted, finishing it", e)
                switcher.recover()
            }
        } finally {
            switcher.releaseLock()
        }

        if (cancelAdd) {
            // [target] now holds the abandoned new account: remove it, but only if it really never got set up
            val left = AccountMeta.read(AccountSlots.slotDir(dataDir, target))
            if (left?.accountId == null) {
                // Its service was kept alive (sticky) while we were on the new-account screen: stop it first, or
                // Android restarts it and it recreates an empty account in the folder we just removed
                runCatching { stopService(SlotService.intent(this, target)) }
                if (AppProcesses.killAndWait(this, listOf(target))) switcher.removeSlot(target)
                else Log.w(TAG, "The new account's process did not stop, $target kept")
            } else Log.w(TAG, "Cancelled add left a set-up account in $target, kept")
            returnFile.delete()
            withContext(Dispatchers.Main) { openApp(threadAddress) }
            return true
        }

        // The outgoing account's notifications carry reply/mark-read actions bound to the main process,
        // which now holds another account: remove them.
        if (outgoingKey != null) cancelNotificationsOf(outgoingKey)

        withContext(Dispatchers.Main) {
            openApp(threadAddress)
            // The account we left now lives in [target]: start receiving for it.
            SlotService.start(applicationContext, target)
        }
        return true
    }

    private fun cancelNotificationsOf(accountKey: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.activeNotifications.filter { AccountNotifications.isOurs(it.tag, accountKey) }
            .forEach { nm.cancel(it.tag, it.id) }
    }

    private fun openApp(threadAddress: String?) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK) ?: return
        val conversation = threadAddress
            ?.let { runCatching { Address.fromSerialized(it) as? Address.Conversable }.getOrNull() }
            ?.let { ConversationActivityV2.createIntent(this, it) }
        if (conversation == null) {
            startActivity(launch)
        } else {
            TaskStackBuilder.create(this).addNextIntent(launch).addNextIntent(conversation).startActivities()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AccountSwitch"
        const val EXTRA_SLOT = "slot"
        const val EXTRA_ACCOUNT_ID = "account_id"
        const val EXTRA_THREAD_ADDRESS = "thread_address"
        const val EXTRA_ADD = "add"
        const val EXTRA_CANCEL_ADD = "cancel_add"
        private const val RETURN_TO_FILE = "add_return_to"

        /** Leave the (not yet set up) new account and go back to the account we came from. */
        fun cancelAddIntent(context: Context): Intent =
            Intent(context, AccountSwitchActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_CANCEL_ADD, true)

        /** Whether the new-account screen can go back to an existing account. */
        fun canCancelAdd(context: Context): Boolean =
            runCatching { AccountDirectory(AccountSlots.realDataDir(context)).returnSlotForCancelledAdd(null) != null }
                .getOrDefault(false)

        fun switchIntent(context: Context, slot: String, accountId: String? = null, threadAddress: String? = null): Intent =
            Intent(context, AccountSwitchActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_SLOT, slot)
                .putExtra(EXTRA_ACCOUNT_ID, accountId)
                .putExtra(EXTRA_THREAD_ADDRESS, threadAddress)

        fun addAccountIntent(context: Context): Intent =
            Intent(context, AccountSwitchActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_ADD, true)

        /** For notifications of an inactive account: switch to it and open the conversation. */
        fun pendingIntent(context: Context, slot: String, accountId: String, threadAddress: String?): PendingIntent =
            PendingIntent.getActivity(
                context,
                (accountId + threadAddress).hashCode(),
                switchIntent(context, slot, accountId, threadAddress),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
    }
}
