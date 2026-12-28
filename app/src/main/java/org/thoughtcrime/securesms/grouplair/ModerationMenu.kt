package org.thoughtcrime.securesms.grouplair

import androidx.annotation.StringRes
import network.loki.messenger.R

/** Which grouplair moderation options to offer, based on what the bot says the user may do. */
object ModerationMenu {
    enum class Option(val action: String, @StringRes val label: Int, val needsConfirm: Boolean = false) {
        DELETE("delete", R.string.sucsession_mod_delete),
        WARN("warn", R.string.sucsession_mod_warn),
        TIMEOUT_30M("timeout", R.string.sucsession_mod_timeout_30m),
        TIMEOUT_2H("timeout", R.string.sucsession_mod_timeout_2h),
        TIMEOUT_1D("timeout", R.string.sucsession_mod_timeout_1d),
        MUTE("mute_member", R.string.sucsession_mod_mute),
        KICK("kick", R.string.sucsession_mod_kick, needsConfirm = true),
        BAN("ban", R.string.sucsession_mod_ban, needsConfirm = true),
        MUTE_GROUP("mute_group", R.string.sucsession_mod_mute_group),
        UNMUTE_GROUP("unmute_group", R.string.sucsession_mod_unmute_group),
        SLEEP("sleep", R.string.sucsession_mod_sleep),
        WAKE("wake", R.string.sucsession_mod_wake),
    }

    data class Request(val action: String, val minutes: Int? = null)

    private val MEMBER_OPTIONS = listOf(Option.WARN, Option.TIMEOUT_30M, Option.TIMEOUT_2H, Option.TIMEOUT_1D, Option.MUTE, Option.KICK, Option.BAN)

    /** Options for one message: delete (needs the network hash) and, for others' messages, actions on the author. */
    fun messageOptions(allowed: List<String>, incoming: Boolean, hasHash: Boolean): List<Option> = buildList {
        if (hasHash && "delete" in allowed) add(Option.DELETE)
        if (incoming) addAll(MEMBER_OPTIONS.filter { it.action in allowed })
    }

    fun groupOptions(allowed: List<String>): List<Option> =
        listOf(Option.MUTE_GROUP, Option.UNMUTE_GROUP, Option.SLEEP, Option.WAKE).filter { it.action in allowed }

    fun request(option: Option): Request = when (option) {
        Option.TIMEOUT_30M -> Request("timeout", 30)
        Option.TIMEOUT_2H -> Request("timeout", 120)
        Option.TIMEOUT_1D -> Request("timeout", 1440)
        else -> Request(option.action)
    }

    @StringRes
    fun resultText(status: String?): Int = when (status) {
        null -> R.string.sucsession_join_timeout
        "done" -> R.string.sucsession_mod_done
        "denied" -> R.string.sucsession_mod_denied
        "not_admin" -> R.string.sucsession_mod_not_admin
        "protected" -> R.string.sucsession_mod_protected
        else -> R.string.sucsession_join_error
    }
}
