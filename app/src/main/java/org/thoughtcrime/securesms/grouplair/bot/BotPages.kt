package org.thoughtcrime.securesms.grouplair.bot

import androidx.annotation.StringRes
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import network.loki.messenger.R

/** One line on a settings page. [path] = the setting in the bot; [needs] = switch that must be on for this line to matter. */
sealed interface BotSetting {
    val path: String
    @get:StringRes val title: Int
    val needs: String?

    /** [also] = other settings that go along when it is switched on. */
    data class Toggle(override val path: String, @StringRes override val title: Int, @StringRes val desc: Int? = null, override val needs: String? = null,
                      val also: Map<String, JsonElement> = emptyMap()) : BotSetting
    data class Choice(override val path: String, @StringRes override val title: Int, val options: List<Option>, override val needs: String? = null) : BotSetting
    data class Text(override val path: String, @StringRes override val title: Int, val vars: List<BotVar> = emptyList(), override val needs: String? = null,
                    @StringRes val hint: Int = R.string.grouplair_bot_not_set) : BotSetting
    data class Words(override val path: String, @StringRes override val title: Int, @StringRes val desc: Int, override val needs: String? = null) : BotSetting

    data class Option(val value: JsonElement, @StringRes val label: Int)
}

data class BotSection(@StringRes val title: Int, val rows: List<BotSetting>)

enum class BotPage(@StringRes val title: Int, val sections: List<BotSection>) {
    FILTERS(R.string.grouplair_bot_filters, listOf(
        BotSection(R.string.grouplair_bot_links, listOf(
            BotSetting.Toggle("antiLink.enabled", R.string.grouplair_bot_links_on, R.string.grouplair_bot_links_on_desc),
            BotSetting.Choice("antiLink.scope", R.string.grouplair_bot_for_whom, BotOptions.SCOPE, "antiLink.enabled"),
            BotSetting.Words("antiLink.allowedDomains", R.string.grouplair_bot_allowed_sites, R.string.grouplair_bot_allowed_sites_desc, "antiLink.enabled"),
            BotSetting.Choice("antiLink.action", R.string.grouplair_bot_action, BotOptions.ACTION, "antiLink.enabled"),
        )),
        BotSection(R.string.grouplair_bot_words, listOf(
            BotSetting.Toggle("wordFilter.enabled", R.string.grouplair_bot_words_on, R.string.grouplair_bot_words_on_desc),
            BotSetting.Words("wordFilter.words", R.string.grouplair_bot_words_list, R.string.grouplair_bot_words_list_desc, "wordFilter.enabled"),
            BotSetting.Choice("wordFilter.action", R.string.grouplair_bot_action, BotOptions.ACTION, "wordFilter.enabled"),
        )),
        BotSection(R.string.grouplair_bot_spam, listOf(
            BotSetting.Toggle("spam.enabled", R.string.grouplair_bot_spam_on, R.string.grouplair_bot_spam_on_desc),
            BotSetting.Toggle("spam.flood.enabled", R.string.grouplair_bot_flood, R.string.grouplair_bot_flood_desc, "spam.enabled"),
            BotSetting.Toggle("spam.duplicates.enabled", R.string.grouplair_bot_duplicates, R.string.grouplair_bot_duplicates_desc, "spam.enabled"),
            BotSetting.Toggle("spam.mentions.enabled", R.string.grouplair_bot_mentions, null, "spam.enabled"),
            BotSetting.Toggle("spam.caps.enabled", R.string.grouplair_bot_caps, null, "spam.enabled"),
            BotSetting.Toggle("spam.emoji.enabled", R.string.grouplair_bot_emoji, null, "spam.enabled"),
            BotSetting.Choice("spam.action", R.string.grouplair_bot_action, BotOptions.ACTION, "spam.enabled"),
        )),
        BotSection(R.string.grouplair_bot_types, listOf(
            BotSetting.Toggle("messageTypes.enabled", R.string.grouplair_bot_types_on, R.string.grouplair_bot_types_on_desc),
            BotSetting.Toggle("messageTypes.allowed.text", R.string.grouplair_bot_type_text, null, "messageTypes.enabled"),
            BotSetting.Toggle("messageTypes.allowed.image", R.string.grouplair_bot_type_image, null, "messageTypes.enabled"),
            BotSetting.Toggle("messageTypes.allowed.video", R.string.grouplair_bot_type_video, null, "messageTypes.enabled"),
            BotSetting.Toggle("messageTypes.allowed.gif", R.string.grouplair_bot_type_gif, null, "messageTypes.enabled"),
            BotSetting.Toggle("messageTypes.allowed.voice", R.string.grouplair_bot_type_voice, null, "messageTypes.enabled"),
            BotSetting.Toggle("messageTypes.allowed.audio", R.string.grouplair_bot_type_audio, null, "messageTypes.enabled"),
            BotSetting.Toggle("messageTypes.allowed.document", R.string.grouplair_bot_type_file, null, "messageTypes.enabled"),
            BotSetting.Choice("messageTypes.scope", R.string.grouplair_bot_for_whom, BotOptions.SCOPE, "messageTypes.enabled"),
            BotSetting.Choice("messageTypes.action", R.string.grouplair_bot_action, BotOptions.ACTION, "messageTypes.enabled"),
        )),
    )),
    NEW_MEMBERS(R.string.grouplair_bot_new_members, listOf(
        BotSection(R.string.grouplair_bot_joining, listOf(
            BotSetting.Toggle("newMembers.joinApproval", R.string.grouplair_bot_join_approval, R.string.grouplair_bot_join_approval_desc),
            BotSetting.Toggle("newMembers.captcha.enabled", R.string.grouplair_bot_captcha, R.string.grouplair_bot_captcha_desc),
            BotSetting.Choice("newMembers.captcha.minutes", R.string.grouplair_bot_captcha_minutes, BotOptions.CAPTCHA_MINUTES, "newMembers.captcha.enabled"),
            BotSetting.Toggle("raid.enabled", R.string.grouplair_bot_raid, R.string.grouplair_bot_raid_desc),
            BotSetting.Choice("raid.lockMinutes", R.string.grouplair_bot_raid_minutes, BotOptions.RAID_MINUTES, "raid.enabled"),
        )),
        BotSection(R.string.grouplair_bot_waits, listOf(
            BotSetting.Toggle("newMembers.probation.enabled", R.string.grouplair_bot_post_approval, R.string.grouplair_bot_post_approval_desc,
                also = mapOf("newMembers.probation.mode" to JsonPrimitive("approval"))),
            BotSetting.Toggle("newMembers.waits.enabled", R.string.grouplair_bot_waits_on, R.string.grouplair_bot_waits_on_desc),
            BotSetting.Choice("newMembers.waits.text", R.string.grouplair_bot_wait_text, BotOptions.WAIT, "newMembers.waits.enabled"),
            BotSetting.Choice("newMembers.waits.media", R.string.grouplair_bot_wait_media, BotOptions.WAIT, "newMembers.waits.enabled"),
            BotSetting.Choice("newMembers.waits.voice", R.string.grouplair_bot_wait_voice, BotOptions.WAIT, "newMembers.waits.enabled"),
            BotSetting.Choice("newMembers.waits.files", R.string.grouplair_bot_wait_files, BotOptions.WAIT, "newMembers.waits.enabled"),
            BotSetting.Choice("newMembers.waits.links", R.string.grouplair_bot_wait_links, BotOptions.WAIT, "newMembers.waits.enabled"),
            BotSetting.Toggle("newMembers.waits.notice", R.string.grouplair_bot_wait_notice, R.string.grouplair_bot_wait_notice_desc, "newMembers.waits.enabled"),
        )),
        BotSection(R.string.grouplair_bot_welcome, listOf(
            BotSetting.Toggle("welcome.enabled", R.string.grouplair_bot_welcome_on),
            BotSetting.Text("welcome.text", R.string.grouplair_bot_welcome_text, listOf(BotVar.MEMBER, BotVar.GROUP, BotVar.COUNT), "welcome.enabled"),
            BotSetting.Choice("welcome.where", R.string.grouplair_bot_where, BotOptions.WHERE, "welcome.enabled"),
            BotSetting.Toggle("goodbye.enabled", R.string.grouplair_bot_goodbye_on),
            BotSetting.Text("goodbye.text", R.string.grouplair_bot_goodbye_text, listOf(BotVar.MEMBER, BotVar.GROUP), "goodbye.enabled"),
        )),
    )),
    RULES(R.string.grouplair_bot_rules, listOf(
        BotSection(R.string.grouplair_bot_rules, listOf(
            BotSetting.Text("rules", R.string.grouplair_bot_rules_text, hint = R.string.grouplair_bot_rules_none),
            BotSetting.Toggle("rulesOnJoin.enabled", R.string.grouplair_bot_rules_join, R.string.grouplair_bot_rules_join_desc),
            BotSetting.Choice("rulesOnJoin.where", R.string.grouplair_bot_where, BotOptions.WHERE, "rulesOnJoin.enabled"),
            BotSetting.Toggle("rulesReminder.enabled", R.string.grouplair_bot_rules_reminder, R.string.grouplair_bot_rules_reminder_desc),
            BotSetting.Choice("rulesReminder.every", R.string.grouplair_bot_rules_every, BotOptions.REMINDER, "rulesReminder.enabled"),
        )),
    )),
    WARNINGS(R.string.grouplair_bot_warnings, listOf(
        BotSection(R.string.grouplair_bot_warnings_section, listOf(
            BotSetting.Toggle("warnings.autoKick", R.string.grouplair_bot_auto_kick, R.string.grouplair_bot_auto_kick_desc),
            BotSetting.Choice("warnings.max", R.string.grouplair_bot_warnings_max, BotOptions.WARNINGS, "warnings.autoKick"),
            BotSetting.Choice("warnings.expireDays", R.string.grouplair_bot_warnings_expire, BotOptions.EXPIRE),
            BotSetting.Choice("warnings.where", R.string.grouplair_bot_where, BotOptions.WHERE),
        )),
        BotSection(R.string.grouplair_bot_timeouts, listOf(
            BotSetting.Choice("timeouts.defaultMinutes", R.string.grouplair_bot_timeout_length, BotOptions.TIMEOUT),
            BotSetting.Choice("timeouts.where", R.string.grouplair_bot_where, BotOptions.WHERE),
        )),
        BotSection(R.string.grouplair_bot_reports, listOf(
            BotSetting.Toggle("reports.enabled", R.string.grouplair_bot_reports_on, R.string.grouplair_bot_reports_on_desc),
        )),
    ));

    /** The lines this person can use now: known to the server and to them, and their switch is on. */
    fun visible(group: BotGroup): List<BotSection> = sections.map { s ->
        s.copy(rows = s.rows.filter { r -> r.path in group.paths && !(group.hidesIds && r.path in NOT_IN_HIDDEN) && group[r.path] != null && (r.needs == null || group.isOn(r.needs!!)) })
    }.filter { it.rows.isNotEmpty() }

    companion object {
        /**
         * Hidden ID groups: joining by code goes straight in there, the bot can't hold people back first. And members don't see
         * private messages of the bot there (GroupIdentityInbox only lets machine messages through), so no choice for those.
         */
        val NOT_IN_HIDDEN = setOf("newMembers.joinApproval", "newMembers.waits.notice", "rulesOnJoin.where", "welcome.where", "warnings.where", "timeouts.where")
    }
}

object BotOptions {
    private fun s(value: String, @StringRes label: Int) = BotSetting.Option(JsonPrimitive(value), label)
    private fun n(value: Int, @StringRes label: Int) = BotSetting.Option(JsonPrimitive(value), label)
    private fun wait(mode: String, amount: Int, unit: String, @StringRes label: Int) =
        BotSetting.Option(JsonObject(mapOf("mode" to JsonPrimitive(mode), "amount" to JsonPrimitive(amount), "unit" to JsonPrimitive(unit))), label)

    val ACTION = listOf(s("delete_warn", R.string.grouplair_bot_action_delete_warn), s("delete", R.string.grouplair_bot_action_delete),
        s("warn", R.string.grouplair_bot_action_warn), s("kick", R.string.grouplair_bot_action_kick))
    val SCOPE = listOf(s("everyone", R.string.grouplair_bot_scope_everyone), s("new", R.string.grouplair_bot_scope_new))
    val WHERE = listOf(s("group", R.string.grouplair_bot_where_group), s("private", R.string.grouplair_bot_where_private))
    val WAIT = listOf(wait("now", 1, "days", R.string.grouplair_bot_wait_now), wait("after", 1, "hours", R.string.grouplair_bot_wait_1h),
        wait("after", 1, "days", R.string.grouplair_bot_wait_1d), wait("after", 2, "days", R.string.grouplair_bot_wait_2d),
        wait("after", 3, "days", R.string.grouplair_bot_wait_3d),
        wait("after", 7, "days", R.string.grouplair_bot_wait_7d), wait("never", 1, "days", R.string.grouplair_bot_wait_never))
    val CAPTCHA_MINUTES = listOf(n(2, R.string.grouplair_bot_min_2), n(5, R.string.grouplair_bot_min_5), n(15, R.string.grouplair_bot_min_15), n(60, R.string.grouplair_bot_hour_1))
    val RAID_MINUTES = listOf(n(15, R.string.grouplair_bot_min_15), n(30, R.string.grouplair_bot_min_30), n(60, R.string.grouplair_bot_hour_1), n(240, R.string.grouplair_bot_hour_4))
    val REMINDER = listOf(n(50, R.string.grouplair_bot_every_50), n(100, R.string.grouplair_bot_every_100), n(250, R.string.grouplair_bot_every_250), n(500, R.string.grouplair_bot_every_500))
    val WARNINGS = listOf(n(2, R.string.grouplair_bot_warn_2), n(3, R.string.grouplair_bot_warn_3), n(5, R.string.grouplair_bot_warn_5))
    val EXPIRE = listOf(n(0, R.string.grouplair_bot_expire_never), n(7, R.string.grouplair_bot_expire_7), n(30, R.string.grouplair_bot_expire_30), n(90, R.string.grouplair_bot_expire_90))
    val TIMEOUT = listOf(n(30, R.string.grouplair_bot_min_30), n(60, R.string.grouplair_bot_hour_1), n(240, R.string.grouplair_bot_hour_4), n(1440, R.string.grouplair_bot_day_1))

    /** The option that matches [value]; null when it was set to something else on the website. "now" and "never" ignore the amount. */
    fun selected(options: List<BotSetting.Option>, value: JsonElement?): BotSetting.Option? = options.firstOrNull { o ->
        val a = o.value; val b = value
        if (a is JsonObject && b is JsonObject) a.text("mode") == b.text("mode") && (a.text("mode") != "after" || (a.int("amount") == b.int("amount") && a.text("unit") == b.text("unit")))
        else a is JsonPrimitive && b is JsonPrimitive && a.content == b.content
    }

    /** What to show for a value that is not in our list, for example "5 days". */
    fun custom(value: JsonElement?): String = when (value) {
        is JsonObject -> "${value.int("amount")} ${value.text("unit")}"
        is JsonPrimitive -> value.content
        else -> ""
    }
}
