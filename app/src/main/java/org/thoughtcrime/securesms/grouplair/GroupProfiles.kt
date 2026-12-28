package org.thoughtcrime.securesms.grouplair

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.withUserConfigs
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Hex
import javax.inject.Inject
import javax.inject.Singleton

/** Our name/picture inside one protected group. The picture is always its own upload with its own key (spec §8). */
class GroupProfile(val name: String, val picUrl: String?, val picKey: ByteArray?, val updatedSeconds: Long)

@Singleton
class GroupProfiles(
    private val load: () -> String?,
    private val save: (String) -> Unit,
    private val accountName: () -> String,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    @Inject constructor(@ApplicationContext context: Context, configFactory: ConfigFactoryProtocol) : this(
        load = { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) },
        save = { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, it).commit() },
        accountName = { configFactory.withUserConfigs { it.userProfile.getName().orEmpty() } },
    )

    @Volatile private var cache: Map<String, JsonObject>? = null

    /**
     * Default (nothing set, or after a restore): the account's display name, no picture.
     * As long as nobody picked another name for this group, it follows the account name. A new name gets its own time
     * per group: the time of the account profile would link our identities.
     */
    @Synchronized fun get(groupId: AccountId): GroupProfile {
        val account = accountName()
        val stored = all()[groupId.hexString]?.let(::parse)
        if (account.isBlank()) return stored ?: GroupProfile(account, null, null, 0)
        if (stored == null) return GroupProfile(account, null, null, 0).also { write(groupId, it, follows = true) }
        val follows = all()[groupId.hexString]?.get("follows")?.jsonPrimitive?.booleanOrNull
        return when {
            follows == null -> stored.also { write(groupId, it, follows = it.name == account) } // saved by an older version
            follows && stored.name != account ->
                GroupProfile(account, stored.picUrl, stored.picKey, nowSeconds()).also { write(groupId, it, follows = true) }
            else -> stored
        }
    }

    /** Call before the account name changes: older entries can only be recognised by the name they still share. */
    fun beforeAccountRename() = all().keys.forEach { get(AccountId(it)) }

    private fun parse(o: JsonObject): GroupProfile {
        return GroupProfile(
            name = o["name"]?.jsonPrimitive?.content.orEmpty(),
            picUrl = o["url"]?.jsonPrimitive?.content,
            picKey = o["key"]?.jsonPrimitive?.content?.let(Hex::fromStringCondensed),
            updatedSeconds = o["at"]?.jsonPrimitive?.longOrNull ?: 0,
        )
    }

    @Synchronized fun set(groupId: AccountId, profile: GroupProfile) =
        write(groupId, profile, follows = profile.name == accountName())

    private fun write(groupId: AccountId, profile: GroupProfile, follows: Boolean) {
        val entry = JsonObject(buildMap {
            put("name", JsonPrimitive(profile.name))
            profile.picUrl?.let { put("url", JsonPrimitive(it)) }
            profile.picKey?.let { put("key", JsonPrimitive(Hex.toStringCondensed(it))) }
            put("at", JsonPrimitive(profile.updatedSeconds))
            put("follows", JsonPrimitive(follows))
        })
        val next = all() + (groupId.hexString to entry)
        save(JsonObject(next).toString())
        cache = next
    }

    private fun all(): Map<String, JsonObject> = cache ?: runCatching {
        Json.parseToJsonElement(load()!!).jsonObject.mapValues { it.value.jsonObject }
    }.getOrElse { emptyMap() }.also { cache = it }

    companion object {
        private const val PREFS = "grouplair_group_profiles"
        private const val KEY = "profiles"
    }
}
