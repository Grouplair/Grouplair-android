package org.thoughtcrime.securesms.grouplair.bot

import dagger.Binds
import dagger.Module
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import network.loki.messenger.libsession_util.ED25519
import org.session.libsession.messaging.messages.Destination
import org.session.libsession.network.SnodeClock
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Hex
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.api.server.JsonServerApi
import org.thoughtcrime.securesms.api.server.ServerApiErrorManager
import org.thoughtcrime.securesms.api.server.ServerApiExecutor
import org.thoughtcrime.securesms.api.server.ServerApiRequest
import org.thoughtcrime.securesms.api.server.execute
import org.thoughtcrime.securesms.grouplair.GrouplairProtocol
import org.thoughtcrime.securesms.grouplair.GrouplairSearchPaths
import org.thoughtcrime.securesms.grouplair.SendIdentity
import org.thoughtcrime.securesms.grouplair.firstToFinish
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/** Status of an answer; [OFFLINE] and [REPLAY] matter to the app, the others come straight from the server. */
object BotStatus {
    const val OK = "ok"
    const val DONE = "done"
    const val CHANGED = "changed"
    const val OFFLINE = "offline"
    /** The server had this very request before: an answer got lost and the network layer sent it again. */
    const val REPLAY = "replay"
}

val JsonObject.status: String get() = (this["status"] as? JsonPrimitive)?.contentOrNull.orEmpty()

/** Builds the signed body of POST /bot. */
object BotRequestSigner {
    const val DOMAIN = "grouplair-bot-api-v1"

    /** [edSecret] = libsodium secret key (seed + public key), [id] = the Session ID that belongs to it. */
    fun body(op: String, groupId: String?, params: Map<String, JsonElement>, id: String, edSecret: ByteArray, timeMs: Long, nonce: String,
             sign: (message: ByteArray, edSecret: ByteArray) -> ByteArray): JsonObject {
        val req = JsonObject(buildMap {
            putAll(params)
            put("op", JsonPrimitive(op)); put("time", JsonPrimitive(timeMs)); put("nonce", JsonPrimitive(nonce))
            groupId?.let { put("group", JsonPrimitive(it)) }
        }).toString()
        return buildJsonObject {
            put("req", JsonPrimitive(req))
            put("id", JsonPrimitive(id))
            put("ed", JsonPrimitive(Hex.toStringCondensed(edSecret.copyOfRange(32, 64))))
            put("sig", JsonPrimitive(Hex.toStringCondensed(sign((DOMAIN + req).toByteArray(), edSecret))))
        }
    }
}

class BotApi @AssistedInject constructor(
    @Assisted private val payload: JsonObject,
    json: Json,
    errorManager: ServerApiErrorManager,
) : JsonServerApi<JsonObject>(json, errorManager) {
    override val httpMethod: String get() = "POST"
    override val httpEndpoint: String get() = "bot"
    override val responseSerializer: DeserializationStrategy<JsonObject> get() = JsonObject.serializer()
    override fun buildJsonPayload(): JsonElement = payload

    @AssistedFactory
    interface Factory { fun create(payload: JsonObject): BotApi }
}

interface BotAdminClient {
    /** The server's answer; status [BotStatus.OFFLINE] when there was none. [asAccount] = never as our identity in a hidden ID group (owner). */
    suspend fun call(op: String, groupId: String?, params: Map<String, JsonElement> = emptyMap(), asAccount: Boolean = false): JsonObject

    /** A hidden ID group: some things work differently there. */
    fun hidesIds(groupId: String): Boolean
}

/**
 * Management of the Grouplair bot, over the onion network (we never see an IP address). Signed by the account, or in a hidden
 * ID group by our identity in that group: one group per request, so the server can't tell which identities belong together.
 */
@Singleton
class OnionBotAdminClient @Inject constructor(
    private val executor: ServerApiExecutor,
    private val apiFactory: BotApi.Factory,
    private val identities: SendIdentity,
    private val configFactory: ConfigFactoryProtocol,
    private val clock: SnodeClock,
) : BotAdminClient {
    override fun hidesIds(groupId: String): Boolean = runCatching { configFactory.isGrouplairProtected(AccountId(groupId)) }.getOrDefault(false)

    override suspend fun call(op: String, groupId: String?, params: Map<String, JsonElement>, asAccount: Boolean): JsonObject = withContext(Dispatchers.Default) {
        try {
            val group = groupId?.takeUnless { asAccount }?.let(::AccountId)?.takeIf { configFactory.isGrouplairProtected(it) }
            val me = identities.resolve(Destination.Contact(GrouplairProtocol.BOT_ID), group)
            // The network layer keeps trying for minutes without a connection; nobody waits that long for a switch
            val started = System.nanoTime()
            withTimeoutOrNull(TIMEOUT_MS) {
                // Reading may be asked again over another path when a node on the way doesn't answer; a change goes out once
                firstToFinish(attempts = if (op in READ_OPS) 6 else 1, everyMs = ASK_AGAIN_MS, retryFailures = op in READ_OPS) {
                    val nonce = Hex.toStringCondensed(ByteArray(16).also(random::nextBytes))
                    val body = BotRequestSigner.body(op, groupId, params, me.senderId, me.edSecret, clock.currentTimeMillis(), nonce) { msg, key ->
                        ED25519.sign(ed25519PrivateKey = key, message = msg)
                    }
                    executor.execute(ServerApiRequest(GrouplairSearchPaths.BASE_URL, GrouplairSearchPaths.X25519_PUBKEY, apiFactory.create(body)))
                }
            }.also { Log.i("BotTiming", "$op ${if (it == null) "no answer" else "answered"} in ${(System.nanoTime() - started) / 1_000_000} ms") } ?: OFFLINE_ANSWER
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w("BotAdminClient", "$op failed", e)
            OFFLINE_ANSWER
        }
    }

    private companion object {
        /** Answers take 0.3 to 2 seconds; removing someone can take the bot a while longer. */
        const val TIMEOUT_MS = 30_000L
        const val ASK_AGAIN_MS = 4_000L
        /** READ in serverson src/app-api.js: asking twice changes nothing. */
        val READ_OPS = setOf("groups", "group", "members", "inbox", "schedules", "history", "log", "stats", "words", "bans")
        val random = SecureRandom()
        val OFFLINE_ANSWER = JsonObject(mapOf("status" to JsonPrimitive(BotStatus.OFFLINE)))
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BotAdminModule {
    @Binds abstract fun client(impl: OnionBotAdminClient): BotAdminClient
}
