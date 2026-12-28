package org.thoughtcrime.securesms.grouplair.bot

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

private fun JsonObject.prim(key: String) = this[key] as? JsonPrimitive
internal fun JsonObject.text(key: String): String = prim(key)?.contentOrNull.orEmpty()
internal fun JsonObject.bool(key: String): Boolean = prim(key)?.booleanOrNull ?: false
internal fun JsonObject.int(key: String): Int = prim(key)?.intOrNull ?: 0
internal fun JsonObject.long(key: String): Long = prim(key)?.longOrNull ?: 0
internal fun JsonObject.list(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()
internal fun JsonObject.strings(key: String): List<String> = list(key).mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

/** What the bot told us about one group. Everything here was decided by the server for this person. */
data class BotGroup(
    val name: String = "",
    val members: Int = 0,
    val active: Boolean = false,
    val botAdmin: Boolean = false,
    val role: String = "",
    val perms: Set<String> = emptySet(),
    val actions: Set<String> = emptySet(),
    val open: Int = 0,
    val muted: Boolean = false,
    val sleeping: Boolean = false,
    val maxMessage: Int = 2000,
    /** Settings this server knows; an app that is newer or older than the server only shows what both know. */
    val paths: Set<String> = emptySet(),
    val rev: String = "",
    val settings: JsonObject = JsonObject(emptyMap()),
    val hidesIds: Boolean = false,
    val timezone: String = "",
    /** Rights a moderator can get. */
    val modPerms: List<String> = emptyList(),
) {
    val isAdmin: Boolean get() = role == "admin" || role == "owner"
    val moderators: List<BotModerator> get() = (get("moderators") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(BotModerator::parse) }
    val canManage: Boolean get() = "settings" in perms
    val canEditRules: Boolean get() = canManage || "rules" in perms

    operator fun get(path: String): JsonElement? =
        path.split('.').fold<String, JsonElement?>(settings) { node, key -> (node as? JsonObject)?.get(key) }

    fun isOn(path: String): Boolean = (get(path) as? JsonPrimitive)?.booleanOrNull ?: false
    fun number(path: String): Int = (get(path) as? JsonPrimitive)?.intOrNull ?: 0
    fun string(path: String): String = (get(path) as? JsonPrimitive)?.contentOrNull.orEmpty()
    fun words(path: String): List<String> = (get(path) as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

    /** The same group with [changes] filled in, to show a change while it is being saved. */
    fun with(changes: Map<String, JsonElement>): BotGroup {
        val new = changes.entries.fold(settings) { obj, (path, v) -> obj.put(path.split('.'), v) }
        return copy(settings = new, active = (changes["active"] as? JsonPrimitive)?.booleanOrNull ?: active)
    }

    /** New settings from an answer to a change. */
    fun saved(answer: JsonObject): BotGroup {
        val s = answer["settings"] as? JsonObject ?: return this
        return copy(rev = answer.text("rev"), settings = s, active = (s["active"] as? JsonPrimitive)?.booleanOrNull ?: active)
    }

    companion object {
        private fun JsonObject.put(keys: List<String>, value: JsonElement): JsonObject {
            val key = keys.first()
            val child = if (keys.size == 1) value else ((this[key] as? JsonObject) ?: JsonObject(emptyMap())).put(keys.drop(1), value)
            return JsonObject(this + (key to child))
        }

        fun parse(o: JsonObject) = BotGroup(
            name = o.text("name"), members = o.int("members"), active = o.bool("active"), botAdmin = o.bool("botAdmin"), role = o.text("role"),
            perms = o.strings("perms").toSet(), actions = o.strings("actions").toSet(), open = o.int("open"),
            muted = o.bool("muted"), sleeping = o.bool("sleeping"), maxMessage = o.int("maxMessage").takeIf { it > 0 } ?: 2000,
            paths = o.strings("paths").toSet(), rev = o.text("rev"), settings = o["settings"] as? JsonObject ?: JsonObject(emptyMap()),
            timezone = o.text("timezone"), modPerms = o.strings("modPerms"),
        )
    }
}

/** Something that waits for an admin: a join request, a report, ... */
data class BotInboxItem(val id: Long, val ts: Long, val kind: String, val title: String, val detail: String, val targetId: String, val targetName: String,
                        val messageText: String, val actions: List<String>) {
    companion object {
        fun parse(o: JsonObject): BotInboxItem {
            val target = o["target"] as? JsonObject
            return BotInboxItem(o.long("id"), o.long("ts"), o.text("kind"), o.text("title"), o.text("detail"), target?.text("id").orEmpty(), target?.text("name").orEmpty(),
                (o["message"] as? JsonObject)?.text("text").orEmpty(), o.strings("actions"))
        }

        fun parseAll(o: JsonObject): List<BotInboxItem> = o.list("items").mapNotNull { (it as? JsonObject)?.let(::parse) }
    }
}

data class BotModerator(val id: String, val name: String, val perms: List<String>) {
    fun toJson() = JsonObject(mapOf("id" to JsonPrimitive(id), "name" to JsonPrimitive(name), "perms" to JsonArray(perms.map(::JsonPrimitive))))
    companion object { fun parse(o: JsonObject) = BotModerator(o.text("id"), o.text("name"), o.strings("perms")) }
}

data class BotMember(val id: String, val name: String, val admin: Boolean, val bot: Boolean, val pending: Boolean, val warnings: Int, val muted: Boolean, val mutedUntil: Long,
                     val lastAt: Long, val messages30d: Int) {
    val shown: String get() = name.ifEmpty { shortId(id) }
    companion object {
        fun shortId(id: String) = if (id.length > 14) id.take(8) + "…" + id.takeLast(4) else id
        fun parseAll(o: JsonObject): List<BotMember> = o.list("members").mapNotNull { it as? JsonObject }.map {
            BotMember(it.text("id"), it.text("name"), it.bool("admin"), it.bool("bot"), it.bool("pending"), it.int("warnings"), it.long("mutedUntil") > 0,
                if (it.bool("mutedForever")) 0 else it.long("mutedUntil"), it.long("lastAt"), it.int("messages30d"))
        }.sortedWith(compareByDescending<BotMember> { it.admin }.thenBy { it.shown.lowercase() })
    }
}

/** A message the bot posts by itself. [at] is only used for "once" and as the start of "every so many hours". */
data class BotSchedule(val id: Long? = null, val text: String = "", val kind: String = "daily", val time: String = "09:00", val days: Set<Int> = setOf(1), val interval: Int = 360,
                       val at: Long = 0, val enabled: Boolean = true, val next: Long = 0) {
    fun toJson() = JsonObject(buildMap {
        id?.let { put("id", JsonPrimitive(it)) }
        put("text", JsonPrimitive(text)); put("kind", JsonPrimitive(kind)); put("time", JsonPrimitive(time)); put("enabled", JsonPrimitive(enabled))
        put("days", JsonArray(days.sorted().map(::JsonPrimitive))); put("interval", JsonPrimitive(interval)); if (at > 0) put("at", JsonPrimitive(at))
    })

    companion object {
        fun parse(o: JsonObject) = BotSchedule(o.long("id"), o.text("text"), o.text("kind"), o.text("time").ifEmpty { "09:00" }, o.list("days").mapNotNull { (it as? JsonPrimitive)?.intOrNull }.toSet(),
            o.int("interval").takeIf { it > 0 } ?: 360, o.long("at"), o.bool("enabled"), o.long("next"))
        fun parseAll(o: JsonObject) = o.list("schedules").mapNotNull { (it as? JsonObject)?.let(::parse) }
    }
}
