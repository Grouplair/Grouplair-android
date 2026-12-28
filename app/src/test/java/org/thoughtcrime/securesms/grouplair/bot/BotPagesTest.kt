package org.thoughtcrime.securesms.grouplair.bot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The answer of the real server (settings and defaults, made with src/app-api.js PATHS). */
internal fun serverGroup(): JsonObject = Json.parseToJsonElement(BotPagesTest::class.java.getResource("/bot_group.json")!!.readText()).jsonObject

class BotPagesTest {
    private val group = BotGroup.parse(serverGroup())
    private val rows = BotPage.entries.flatMap { it.sections }.flatMap { it.rows }

    @Test fun `every setting exists on the server and has the right type`() {
        rows.forEach { r ->
            assertTrue(r.path, r.path in group.paths)
            val v = group[r.path]
            when (r) {
                is BotSetting.Toggle -> assertNotNull(r.path, (v as JsonPrimitive).booleanOrNull)
                is BotSetting.Text -> assertTrue(r.path, (v as JsonPrimitive).isString)
                is BotSetting.Words -> assertTrue(r.path, v is JsonArray)
                is BotSetting.Choice -> assertNotNull("standard value of ${r.path} is not a choice: $v", BotOptions.selected(r.options, v))
            }
            r.needs?.let { n -> assertTrue(n, rows.any { it is BotSetting.Toggle && it.path == n }) }
            if (r is BotSetting.Toggle) r.also.keys.forEach { assertTrue(it, it in group.paths) }
        }
        assertEquals("no setting twice", rows.size, rows.map { it.path }.toSet().size)
    }

    @Test fun `choices have the same type as the setting`() = rows.filterIsInstance<BotSetting.Choice>().forEach { r ->
        r.options.forEach { o -> assertEquals(r.path, (group[r.path] as? JsonPrimitive)?.isString, (o.value as? JsonPrimitive)?.isString) }
    }

    @Test fun `details only show when their switch is on`() {
        fun paths(g: BotGroup) = BotPage.FILTERS.visible(g).flatMap { it.rows }.map { it.path }
        assertFalse("antiLink.action" in paths(group))
        assertTrue("antiLink.action" in paths(group.with(mapOf("antiLink.enabled" to JsonPrimitive(true)))))
    }

    @Test fun `a moderator who may only change the rules sees only the rules`() {
        val g = BotGroup.parse(JsonObject(serverGroup() + ("settings" to JsonObject(mapOf("rules" to JsonPrimitive("Be kind")))) + ("perms" to JsonArray(listOf(JsonPrimitive("rules"))))))
        assertFalse(g.canManage); assertTrue(g.canEditRules)
        assertEquals(listOf(BotPage.RULES), BotPage.entries.filter { it.visible(g).isNotEmpty() })
        assertEquals(listOf("rules"), BotPage.RULES.visible(g).single().rows.map { it.path })
    }

    @Test fun `hidden ID groups - no choices for private messages, which don't arrive there`() {
        val all = listOf("rulesOnJoin.enabled", "welcome.enabled", "newMembers.waits.enabled").associateWith { JsonPrimitive(true) }
        fun paths(g: BotGroup) = BotPage.entries.flatMap { it.visible(g) }.flatMap { it.rows }.map { it.path }.toSet()
        assertEquals(BotPage.NOT_IN_HIDDEN, paths(group.with(all)) - paths(group.with(all).copy(hidesIds = true)))
    }

    @Test fun `a setting the server doesn't know is hidden`() {
        val g = group.copy(paths = group.paths - "welcome.enabled")
        assertFalse(BotPage.NEW_MEMBERS.visible(g).flatMap { it.rows }.any { it.path == "welcome.enabled" })
    }

    @Test fun `values from the website that are not in our list stay visible`() {
        val five = JsonObject(mapOf("mode" to JsonPrimitive("after"), "amount" to JsonPrimitive(5), "unit" to JsonPrimitive("days")))
        assertNull(BotOptions.selected(BotOptions.WAIT, five))
        assertEquals("5 days", BotOptions.custom(five))
        val never = JsonObject(mapOf("mode" to JsonPrimitive("never"), "amount" to JsonPrimitive(9), "unit" to JsonPrimitive("hours")))
        assertEquals(BotOptions.WAIT.last(), BotOptions.selected(BotOptions.WAIT, never))
    }

    @Test fun `changing one value keeps the others`() {
        val g = group.with(mapOf("spam.flood.enabled" to JsonPrimitive(false), "active" to JsonPrimitive(true)))
        assertFalse(g.isOn("spam.flood.enabled")); assertEquals(6, g.number("spam.flood.messages")); assertTrue(g.active)
    }

    @Test fun `texts show names instead of codes and go back unchanged`() {
        val t = "Welcome to *{group}*, {mention}! {unknown}"
        assertEquals("Welcome to *[Group name]*, [Member]! {unknown}", BotText.toEditor(t))
        assertEquals(t, BotText.fromEditor(BotText.toEditor(t)))
        assertEquals("Welcome to Alpha, @Anna!", BotText.preview("Welcome to *[Group name]*, [member]!", "Alpha"))
        assertEquals("2 * 3 * 4", BotText.preview("2 * 3 * 4", "x"))
    }

    @Test fun `words from lines and commas`() = assertEquals(listOf("spam", "buy now", "x"), BotWords.parse("Spam\n buy now ,x\n\nspam,"))
}
