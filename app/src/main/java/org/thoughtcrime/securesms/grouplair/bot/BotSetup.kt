package org.thoughtcrime.securesms.grouplair.bot

import androidx.annotation.StringRes
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import network.loki.messenger.R

/** Sensible settings for a kind of group (the same ones the website had). */
enum class BotTemplate(@StringRes val title: Int, @StringRes val desc: Int, val changes: Map<String, JsonElement>) {
    FRIENDS(R.string.grouplair_bot_tpl_friends, R.string.grouplair_bot_tpl_friends_desc,
        on("wordFilter", "spam", "welcome", "reports") + warnings(false, 14)),
    COMMUNITY(R.string.grouplair_bot_tpl_community, R.string.grouplair_bot_tpl_community_desc,
        on("wordFilter", "antiLink", "spam", "welcome", "reports") + waits(1) + warnings(false, 30)),
    MARKET(R.string.grouplair_bot_tpl_market, R.string.grouplair_bot_tpl_market_desc,
        on("antiLink", "spam", "messageTypes") + waits(2) + warnings(true, 30) + mapOf("spam.duplicates.count" to JsonPrimitive(2)) +
            mapOf("text" to true, "image" to true, "video" to false, "gif" to false, "voice" to false, "audio" to false, "document" to false).map { "messageTypes.allowed.${it.key}" to JsonPrimitive(it.value) }),
    PUBLIC(R.string.grouplair_bot_tpl_public, R.string.grouplair_bot_tpl_public_desc,
        on("wordFilter", "antiLink", "spam", "raid", "newMembers.captcha", "reports") + waits(1) + warnings(true, 60)),
}

private fun on(vararg parts: String): Map<String, JsonElement> = parts.associate { "$it.enabled" to JsonPrimitive(true) }
private fun wait(mode: String, days: Int) = JsonObject(mapOf("mode" to JsonPrimitive(mode), "amount" to JsonPrimitive(days), "unit" to JsonPrimitive("days")))
private fun waits(days: Int): Map<String, JsonElement> = on("newMembers.waits") + ("newMembers.waits.text" to wait("now", 1)) +
    listOf("media", "voice", "files", "links").associate { "newMembers.waits.$it" to wait("after", days) }
private fun warnings(autoKick: Boolean, expireDays: Int): Map<String, JsonElement> =
    mapOf("warnings.autoKick" to JsonPrimitive(autoKick), "warnings.max" to JsonPrimitive(3), "warnings.expireDays" to JsonPrimitive(expireDays))

object BotSetup {
    /** The settings of [from] that are different in [to]; people and the on/off switch stay as they are. */
    fun copyable(from: BotGroup, to: BotGroup): Map<String, JsonElement> = from.paths
        .filter { it in to.paths && it != "active" && it != "moderators" && !it.endsWith(".exempt") && !(to.hidesIds && it in BotPage.NOT_IN_HIDDEN) }
        .mapNotNull { p -> from[p]?.takeIf { it != to[p] }?.let { p to it } }.toMap()
}
