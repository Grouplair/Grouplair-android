package org.thoughtcrime.securesms.grouplair.bot

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BotAdminApiTest {
    private val secret = ByteArray(64) { it.toByte() }

    @Test fun `signs exactly the text that is sent`() {
        var signed = ByteArray(0)
        val b = BotRequestSigner.body("group", "03aa", mapOf("item" to JsonPrimitive(5)), "05bb", secret, 1234, "ab".repeat(16)) { msg, key ->
            assertArrayEquals(secret, key); signed = msg; byteArrayOf(1, 2, -1)
        }
        assertEquals("grouplair-bot-api-v1" + b.text("req"), String(signed))
        assertEquals("0102ff", b.text("sig"))
        assertEquals("05bb", b.text("id"))
        assertEquals((32..63).joinToString("") { "%02x".format(it) }, b.text("ed"))
        val req = Json.parseToJsonElement(b.text("req")).jsonObject
        assertEquals("group", req.text("op")); assertEquals("03aa", req.text("group")); assertEquals(1234, req.long("time")); assertEquals(5, req.int("item"))
    }

    @Test fun `extra fields can't replace who, when or what`() {
        val b = BotRequestSigner.body("inbox", null, mapOf("op" to JsonPrimitive("post"), "time" to JsonPrimitive(1)), "05", secret, 99, "n") { _, _ -> ByteArray(0) }
        val req = Json.parseToJsonElement(b.text("req")).jsonObject
        assertEquals("inbox", req.text("op")); assertEquals(99, req.long("time")); assertEquals(null, req["group"])
    }
}
