package org.thoughtcrime.securesms.grouplair

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.text.Normalizer

/** Group names that suggest illegal content can't be used (2026-12-24). The server checks the same rules (name_filter.json). */
object NameFilter {
    internal val rules by lazy {
        val text = checkNotNull(NameFilter::class.java.getResourceAsStream("/name_filter.json")) { "name_filter.json missing" }
            .use { it.readBytes().decodeToString() }
        Json.parseToJsonElement(text).jsonObject
    }
    private val patterns by lazy { rules.getValue("patterns").jsonObject.map { (rule, rx) -> rule to Regex(rx.jsonPrimitive.content) } }

    private val marks = Regex("[\\p{Mn}\\p{Cf}]")
    private val spaces = Regex("\\s+")
    private val spelled = Regex("(?<![a-z0-9])[a-z0-9](?:[ ._*\\-][a-z0-9]){3,}(?![a-z0-9])")
    private val separators = Regex("[ ._*\\-]")
    private val word = Regex("[a-z0-9$@!]+")
    private const val LEET = "013457$@!"
    private const val PLAIN = "oieastsai"

    /** The rule a name breaks, or null when the name is fine. */
    fun blocked(name: String): String? =
        variants(name).firstNotNullOfOrNull { v -> patterns.firstOrNull { it.second.containsMatchIn(v) }?.first }

    private fun variants(name: String): List<String> {
        val t = Normalizer.normalize(name, Normalizer.Form.NFKD).replace(marks, "").lowercase().replace(spaces, " ")
        val joined = spelled.replace(t) { it.value.replace(separators, "") }
        val leet = word.replace(t) { m ->
            if (m.value.none { it in 'a'..'z' }) m.value
            else m.value.map { c -> LEET.indexOf(c).let { i -> if (i < 0) c else PLAIN[i] } }.joinToString("")
        }
        return listOf(t, joined, leet)
    }
}
