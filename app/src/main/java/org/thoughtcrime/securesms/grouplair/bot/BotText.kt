package org.thoughtcrime.securesms.grouplair.bot

/**
 * Texts the bot fills in ("Welcome to {group}"). People never see the codes: the editor shows [Group name], which goes back to
 * {group} when saving.
 */
enum class BotVar(val code: String, val label: String, val example: String) {
    MEMBER("mention", "Member", "@Anna"),
    NAME("name", "Name", "Anna"),
    GROUP("group", "Group name", "Your group"),
    RULES("rules", "Rules", "Be kind. No spam."),
    COUNT("count", "Number of members", "48"),
}

object BotText {
    fun toEditor(text: String, vars: List<BotVar> = BotVar.entries): String = vars.fold(text) { t, v -> t.replace("{${v.code}}", "[${v.label}]") }
    fun fromEditor(text: String, vars: List<BotVar> = BotVar.entries): String = vars.fold(text) { t, v -> t.replace("[${v.label}]", "{${v.code}}", ignoreCase = true) }

    /** How it will look in the group. */
    fun preview(editorText: String, group: String, rules: String = "", vars: List<BotVar> = BotVar.entries): String = vars.fold(editorText) { t, v ->
        val value = when {
            v == BotVar.GROUP && group.isNotBlank() -> group
            v == BotVar.RULES && rules.isNotBlank() -> rules
            else -> v.example
        }
        t.replace("[${v.label}]", value, ignoreCase = true)
    }.let(::plain)

    /** Without the bot's *bold* and _italic_ signs. */
    fun plain(text: String): String = text.replace(Regex("(?<![\\p{L}\\p{N}])([*_])(\\S(?:.*?\\S)?)\\1(?![\\p{L}\\p{N}])"), "$2")
}
