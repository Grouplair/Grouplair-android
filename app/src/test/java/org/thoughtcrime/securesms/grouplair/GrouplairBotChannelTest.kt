package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrouplairBotChannelTest {
    private val sent = mutableListOf<String>()
    private val channel = GrouplairBotChannel(send = { t, _ -> sent += t }, newId = { "id0000000000000a" }, timeoutMs = 90_000)
    private val bot = GrouplairProtocol.BOT_ID
    private fun reply(status: String, id: String = "id0000000000000a") =
        GrouplairProtocol.MARKER + """{"id":"$id","ok":true,"status":"$status","name":"Cats"}"""

    @Test fun replyWithMatchingIdCompletesJoin() = runTest {
        val result = async { channel.join("ABCDEFGH") }
        runCurrent()
        assertEquals(GrouplairProtocol.joinRequest("id0000000000000a", "ABCDEFGH"), sent.single())
        assertTrue(channel.onIncoming(bot, isSenderSelf = false, text = reply("invited")))
        assertEquals("invited", result.await()!!.status)
    }

    @Test fun replyFromOtherSenderNotConsumed() {
        assertFalse(channel.onIncoming("05" + "11".repeat(32), isSenderSelf = false, text = reply("invited")))
    }

    @Test fun normalMessageFromBotNotConsumed() {
        assertFalse(channel.onIncoming(bot, isSenderSelf = false, text = "Hi! Send me a group code."))
    }

    @Test fun selfSyncedMachineMessageConsumed() {
        assertTrue(channel.onIncoming("05" + "22".repeat(32), isSenderSelf = true, text = GrouplairProtocol.joinRequest("x", "ABCDEFGH")))
    }

    @Test fun lateReplyConsumedButIgnored() {
        assertTrue(channel.onIncoming(bot, isSenderSelf = false, text = reply("invited", id = "nobodywaits00000")))
    }

    @Test fun timeoutReturnsNull() = runTest {
        val result = async { channel.join("ABCDEFGH") }
        advanceTimeBy(90_001)
        assertNull(result.await())
    }
}
