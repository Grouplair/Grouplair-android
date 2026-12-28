package org.thoughtcrime.securesms.grouplair

import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.IdPrefix
import org.thoughtcrime.securesms.api.error.UnhandledStatusCodeException
import org.thoughtcrime.securesms.api.server.JsonServerApi
import org.thoughtcrime.securesms.api.server.ServerApiErrorManager
import org.thoughtcrime.securesms.api.server.ServerApiExecutor
import org.thoughtcrime.securesms.api.server.ServerApiRequest
import org.thoughtcrime.securesms.api.server.execute
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class GrouplairNameResponse(@SerialName("session_id") val sessionId: String)

class GrouplairNameApi @AssistedInject constructor(
    @Assisted private val path: String,
    json: Json,
    errorManager: ServerApiErrorManager,
) : JsonServerApi<GrouplairNameResponse>(json, errorManager) {
    override val httpMethod: String get() = "GET"
    override val httpEndpoint: String get() = path
    override val responseSerializer: DeserializationStrategy<GrouplairNameResponse> get() = GrouplairNameResponse.serializer()
    override fun buildJsonPayload(): JsonElement? = null

    @AssistedFactory
    interface Factory { fun create(path: String): GrouplairNameApi }
}

/** Grouplair @names of verified VIPs (spec §5c), resolved via grouplair-search over the onion network. */
@Singleton
class GrouplairNames(private val fetch: suspend (path: String) -> String?) {
    @Inject constructor(executor: ServerApiExecutor, apiFactory: GrouplairNameApi.Factory) : this(
        fetch = { path ->
            executor.execute(ServerApiRequest(GrouplairSearchPaths.BASE_URL, GrouplairSearchPaths.X25519_PUBKEY,
                apiFactory.create(path))).sessionId
        },
    )

    /** The VIP's Session ID, or null (invalid name, unknown, or no answer). */
    suspend fun resolve(input: String): AccountId? = try { lookup(input) } catch (e: IOException) { null }

    /**
     * Like [resolve], but null only means "no VIP has this name"; without a clear answer it throws. A Grouplair name
     * goes before the same name in Session's own name service, so a failed lookup must never fall through to that:
     * the user would end up with somebody else.
     */
    suspend fun lookup(input: String): AccountId? {
        val name = normalize(input) ?: return null
        val id = firstAnswer(name) ?: return null
        return AccountId.fromStringOrNull(id)?.takeIf { it.prefix == IdPrefix.STANDARD }
            ?: throw IOException("Invalid answer for this Grouplair name")
    }

    /**
     * An onion path can hang for minutes without an error, so don't wait for one: start another attempt (usually over
     * another path) every [RETRY_AFTER_MS] and take the first clear answer. Null = the server says nobody has it.
     */
    private suspend fun firstAnswer(name: String): String? = coroutineScope {
        val results = Channel<Result<String?>>(ATTEMPTS)
        val attempts = List(ATTEMPTS) { n ->
            launch {
                delay(n * RETRY_AFTER_MS)
                results.send(ask(name))
            }
        }
        try {
            var error: Throwable? = null
            repeat(ATTEMPTS) {
                val result = results.receive()
                if (result.isSuccess) return@coroutineScope result.getOrNull()
                error = result.exceptionOrNull()
            }
            throw IOException("No answer for this Grouplair name", error)
        } finally {
            attempts.forEach { it.cancel() }
        }
    }

    private suspend fun ask(name: String): Result<String?> = try { Result.success(fetch("name?n=$name")) } catch (e: Exception) {
        if (e is CancellationException) throw e
        val status = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<UnhandledStatusCodeException>().firstOrNull()
        if (status?.code == 404) Result.success(null) else Result.failure(e)
    }

    companion object {
        private const val ATTEMPTS = 4
        private const val RETRY_AFTER_MS = 6_000L
        /** Room for the last attempt to answer. */
        const val LOOKUP_TIMEOUT_MS = 40_000L
        private val NAME = Regex("[a-z0-9_]{3,32}")
        fun normalize(input: String): String? = input.trim().removePrefix("@").lowercase()
            .let { if (it == "grouplair.com") "grouplair" else it } // the official account's display name
            .takeIf(NAME::matches)
    }
}

/** Members list text for VIPs: after a lookup, the member's real Session ID (memory only). */
object GrouplairVipView {
    fun subtitle(status: String, realId: String?): String =
        listOfNotNull(status.takeIf { it.isNotBlank() }, realId).joinToString(" · ")
}
