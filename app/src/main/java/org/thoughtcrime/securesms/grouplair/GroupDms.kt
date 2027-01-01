package org.thoughtcrime.securesms.grouplair

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.session.libsignal.utilities.AccountId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Private chats between group identities (spec §4): which peer belongs to which protected group, so replies,
 * receipts and the DM policy know the context. Local only; these peers never go into the Contacts config.
 */
@Singleton
class GroupDms(private val load: () -> String?, private val save: (String) -> Unit) {
    @Inject constructor(@ApplicationContext context: Context) : this(
        load = { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) },
        save = { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, it).commit() },
    ) {
        current = this
    }

    private data class State(val peers: Map<String, String>, val left: Set<String>)

    @Volatile private var cache: State? = null

    /** Bumped on every change (the conversation list follows it). */
    val changes = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Every private chat with a group identity (also of groups we left: those stay readable). */
    fun allPeers(): Set<String> = state().peers.keys

    fun groupFor(peerHex: String): AccountId? = state().peers[peerHex.lowercase()]?.let(::AccountId)

    fun groups(): Set<AccountId> = state().peers.values.toSet().map(::AccountId).toSet()

    fun isLeft(groupId: AccountId): Boolean = groupId.hexString in state().left

    @Synchronized fun add(peerHex: String, groupId: AccountId) {
        val s = state()
        write(s.copy(peers = s.peers + (peerHex.lowercase() to groupId.hexString), left = s.left - groupId.hexString))
    }

    /** The user deleted this private chat: forget it (the conversation list drops it, so its thread is removed). */
    @Synchronized fun remove(peerHex: String) {
        val s = state()
        write(s.copy(peers = s.peers - peerHex.lowercase()))
    }

    /** We left / were removed: threads stay readable, sending is refused. */
    @Synchronized fun removeGroup(groupId: AccountId) {
        val s = state()
        write(s.copy(left = s.left + groupId.hexString))
    }

    private fun state(): State = cache ?: parse(load()).also { cache = it }

    private fun write(s: State) {
        save(JsonObject(mapOf(
            "peers" to JsonObject(s.peers.mapValues { JsonPrimitive(it.value) }),
            "left" to JsonArray(s.left.map(::JsonPrimitive)),
        )).toString())
        cache = s
        changes.value = changes.value + 1
    }

    private fun parse(raw: String?): State = runCatching {
        val o = Json.parseToJsonElement(raw!!).jsonObject
        State(
            peers = o["peers"]!!.jsonObject.mapValues { it.value.jsonPrimitive.content },
            left = o["left"]?.jsonArray?.map { it.jsonPrimitive.content }?.toSet().orEmpty(),
        )
    }.getOrElse { State(emptyMap(), emptySet()) }

    companion object {
        /** The app's instance, for code without DI (Recipient, config helpers). */
        @Volatile var current: GroupDms? = null

        fun isPeer(address: org.session.libsession.utilities.Address): Boolean =
            address is org.session.libsession.utilities.Address.Standard && isPeer(address.accountId.hexString)

        fun isPeer(hex: String): Boolean = current?.groupFor(hex) != null

        /**
         * Arrived for the account itself, but the sender is someone we only know through a protected group: those chats go
         * through our identity in that group, never through the account. Group invites are separate and stay.
         */
        fun isForGroupIdentity(message: org.session.libsession.messaging.messages.Message): Boolean =
            message !is org.session.libsession.messaging.messages.control.GroupUpdated && isPeer(message.sender.orEmpty())

        private const val PREFS = "grouplair_group_dms"
        private const val KEY = "state"
    }
}
