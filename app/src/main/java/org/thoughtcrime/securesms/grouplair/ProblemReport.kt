package org.thoughtcrime.securesms.grouplair

import android.content.Context
import android.os.Build
import android.util.Base64
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import network.loki.messenger.BuildConfig
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.accounts.CurrentProcess
import org.thoughtcrime.securesms.api.server.JsonServerApi
import org.thoughtcrime.securesms.api.server.ServerApiErrorManager
import org.thoughtcrime.securesms.api.server.ServerApiExecutor
import org.thoughtcrime.securesms.api.server.ServerApiRequest
import org.thoughtcrime.securesms.api.server.execute
import org.thoughtcrime.securesms.logging.PersistentLogger
import org.thoughtcrime.securesms.media.download.AutoDownloadGate
import org.thoughtcrime.securesms.media.download.AutoDownloadSettings
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class ProblemReportResponse(val ok: Boolean = false)

class ProblemReportApi @AssistedInject constructor(
    @Assisted private val payload: JsonObject,
    json: Json,
    errorManager: ServerApiErrorManager,
) : JsonServerApi<ProblemReportResponse>(json, errorManager) {
    override val httpMethod: String get() = "POST"
    override val httpEndpoint: String get() = "report"
    override val responseSerializer: DeserializationStrategy<ProblemReportResponse> get() = ProblemReportResponse.serializer()
    override fun buildJsonPayload(): JsonElement = payload

    @AssistedFactory
    interface Factory { fun create(payload: JsonObject): ProblemReportApi }
}

/** Sends a problem report, only when the user asks for it, over the onion network (we never see an IP address). */
@Singleton
class ProblemReporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val executor: ServerApiExecutor,
    private val apiFactory: ProblemReportApi.Factory,
    private val logger: PersistentLogger,
    private val downloads: AutoDownloadSettings,
    private val gate: AutoDownloadGate,
    private val login: org.thoughtcrime.securesms.auth.LoginStateRepository,
) {
    /** True when grouplair.com has received the report. */
    suspend fun send(description: String, includeLog: Boolean, crash: Boolean, withAccountId: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        try {
            val fields = linkedMapOf(
                "description" to JsonPrimitive(LogRedactor.redact(description.trim())),
                "app" to JsonPrimitive(appInfo()),
                "crash" to JsonPrimitive(crash),
            )
            // Only when the user switched it on: so a helpful report can be rewarded
            if (withAccountId) login.getLocalNumber()?.let { fields["account_id"] = JsonPrimitive(it) }
            if (includeLog) {
                val log = LogRedactor.redact(logger.readRecentLogs(LogRedactor.MAX_TEXT))
                if (log.isNotBlank()) fields["log"] = JsonPrimitive(LogRedactor.pack(log) { Base64.encodeToString(it, Base64.NO_WRAP) })
            }
            executor.execute(ServerApiRequest(GrouplairSearchPaths.BASE_URL, GrouplairSearchPaths.X25519_PUBKEY,
                apiFactory.create(JsonObject(fields)))).ok
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.w("ProblemReporter", "Could not send the report", e)
            false
        }
    }

    private fun appInfo(): String = listOf(
        "Grouplair ${BuildConfig.VERSION_NAME} (${BuildConfig.CANONICAL_VERSION_CODE})",
        "Android ${Build.VERSION.RELEASE}",
        "${Build.MANUFACTURER} ${Build.MODEL}",
        if (gate.isMetered()) "mobile data" else "Wi-Fi",
        "downloads ${downloads.networkMode}" + (if (downloads.globalEnabled) "" else " off") + (if (downloads.groupsEnabled) "" else " groups off"),
        if (gate.isLowOnSpace()) "low on space" else "space ok",
    ).joinToString(", ")
}

/** Takes Account IDs, links and keys out of a log before it leaves the phone. */
object LogRedactor {
    const val MAX_TEXT = 2_000_000
    const val MAX_PACKED = 550_000

    private val rules = listOf(
        Regex("(?:https?|content|file|session)://\\S+", RegexOption.IGNORE_CASE) to "<link>",
        Regex("(?<![0-9a-f])[0-9a-f]{32,}(?![0-9a-f])", RegexOption.IGNORE_CASE) to "<id>",
        Regex("(?<![A-Za-z0-9+/])[A-Za-z0-9+/]{42,}={1,2}") to "<key>",
    )

    fun redact(text: String): String = rules.fold(text) { t, (rule, with) -> rule.replace(t, with) }

    /** gzip + base64 of the newest part of [text] that fits in [max] characters. */
    fun pack(text: String, max: Int = MAX_PACKED, base64: (ByteArray) -> String): String {
        var part = text
        while (true) {
            val packed = base64(ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(part.toByteArray()) } }.toByteArray())
            if (packed.length <= max || part.length < 1_000) return packed
            part = part.takeLast(part.length / 2)
        }
    }
}

/** Remembers that the app crashed, so the next start can offer to send a report. */
object CrashMarker {
    private fun file(context: Context) = File(context.filesDir, "grouplair_crashed")

    /** Called while the app is crashing: must never throw. Crashes of inactive accounts happen unseen, so they don't count. */
    @JvmStatic
    fun set(context: Context) {
        if (CurrentProcess.slot == null) runCatching { file(context).createNewFile() }
    }

    /** True once after a crash. */
    fun take(context: Context): Boolean = file(context).delete()
}
