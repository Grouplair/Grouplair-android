package org.thoughtcrime.securesms.messagerequests

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.session.libsession.messaging.messages.applyExpiryMode
import org.session.libsession.messaging.messages.signal.OutgoingTextMessage
import org.session.libsession.messaging.messages.visible.VisibleMessage
import org.session.libsession.messaging.sending_receiving.MessageSender
import org.session.libsession.network.SnodeClock
import org.session.libsession.utilities.Address
import org.session.libsession.utilities.recipients.Recipient
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.database.RecipientRepository
import org.thoughtcrime.securesms.database.SmsDatabase
import org.thoughtcrime.securesms.database.ThreadDatabase
import org.thoughtcrime.securesms.database.getOrCreateThreadIdFor
import org.session.libsession.database.StorageProtocol
import org.thoughtcrime.securesms.database.model.MessageId
import org.thoughtcrime.securesms.dependencies.ManagerScope
import org.thoughtcrime.securesms.dependencies.OnAppStartupComponent
import org.thoughtcrime.securesms.pro.ProStatusManager
import org.thoughtcrime.securesms.repository.ConversationRepository
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Sucsession: accepts message requests / group invites automatically when enabled, and sends the
 * configured auto-reply once after a contact request was accepted.
 */
@Singleton
class AutoAcceptManager @Inject constructor(
    private val settings: RequestSettings,
    private val repository: Provider<ConversationRepository>,
    private val recipientRepository: RecipientRepository,
    private val threadDatabase: ThreadDatabase,
    private val smsDatabase: SmsDatabase,
    private val messageSender: Provider<MessageSender>,
    private val proStatusManager: ProStatusManager,
    private val clock: SnodeClock,
    private val storage: StorageProtocol,
    private val autoReplyRegistry: AutoReplyRegistry,
    private val autoAcceptedThreads: AutoAcceptedThreads,
    @param:ManagerScope private val scope: CoroutineScope,
) : OnAppStartupComponent {

    private val attempted = HashSet<Address>()

    override fun onPostAppStarted() {
        scope.launch(Dispatchers.Default) {
            combine(repository.get().observeConversationList(), settings.changes) { threads, _ -> threads }
                .collect { threads ->
                    threads.forEach { t -> maybeAccept(t.recipient) }
                }
        }
    }

    private suspend fun maybeAccept(recipient: Recipient) {
        val kind = kindOf(recipient)
        if (!AutoAcceptRules.shouldAccept(
                kind = kind,
                approved = recipient.approved,
                blocked = recipient.blocked,
                contactsOn = settings.autoAcceptContacts,
                groupsOn = settings.autoAcceptGroups,
            )) return
        val address = recipient.address as? Address.Conversable ?: return
        synchronized(attempted) { if (!attempted.add(address)) return }

        repository.get().acceptMessageRequest(address)
            .onSuccess {
                Log.i(TAG, "Auto-accepted ${kind.name.lowercase()} request")
                if (kind != AutoAcceptRules.Kind.BOT) autoAcceptedThreads.add(address)
                AutoAcceptRules.autoReplyText(kind, settings.autoReplyText)?.let { sendText(address, it) }
            }
            .onFailure { Log.w(TAG, "Auto-accept failed", it) }
    }

    private fun kindOf(r: Recipient): AutoAcceptRules.Kind = when {
        r.address.address.equals(org.thoughtcrime.securesms.grouplair.GrouplairProtocol.BOT_ID, ignoreCase = true) -> AutoAcceptRules.Kind.BOT
        r.address is Address.Standard && r.is1on1 && !r.isLocalNumber -> AutoAcceptRules.Kind.CONTACT
        r.address is Address.Group -> AutoAcceptRules.Kind.GROUP
        else -> AutoAcceptRules.Kind.OTHER
    }

    /** Same path as replying from a notification, so the message shows in the chat and syncs. */
    private fun sendText(address: Address.Conversable, text: String) {
        val threadRecipient = recipientRepository.getRecipientSync(address)
        val message = VisibleMessage()
        message.sentTimestamp = clock.currentTimeMillis()
        // our own copy coming back via sync must not mark the chat as read
        autoReplyRegistry.register(message.sentTimestamp!!)
        message.text = text
        proStatusManager.addProFeatures(message)
        message.applyExpiryMode(threadRecipient)
        val threadId = threadDatabase.getOrCreateThreadIdFor(address)
        message.id = MessageId(
            smsDatabase.insertMessageOutbox(
                threadId,
                OutgoingTextMessage(message, address, threadRecipient.expiryMode.expiryMillis, 0L),
                false,
                clock.currentTimeMillis()
            ),
            false
        )
        messageSender.get().send(message, address)
        // the chat stays unread: the user has not read the request yet
        storage.markConversationAsUnread(threadId)
    }

    companion object {
        private const val TAG = "AutoAcceptManager"
    }
}
