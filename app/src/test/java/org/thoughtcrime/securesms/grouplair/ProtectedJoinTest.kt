package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsignal.utilities.AccountId

class ProtectedJoinTest {
    private val gid = "03" + "ab".repeat(32)
    private val events = mutableListOf<String>()
    private var approveError: Exception? = null
    private var accepted: Triple<String, String, ByteArray>? = null

    private fun reply(status: String, group: String = "", auth: String = "") =
        GrouplairProtocol.Reply(id = "x", ok = status == "ok" || status == "invited", status = status, name = "Cats", group = group, auth = auth)

    private fun join(first: GrouplairProtocol.Reply?, second: GrouplairProtocol.Reply?) = ProtectedJoin(
        join = { events += "join:$it"; first },
        gjoin = { code, g -> events += "gjoin:$code:${g.hexString}"; second },
        markProtected = { events += "protected:${it.hexString}" },
        accept = { g, name, auth -> events += "accept"; accepted = Triple(g.hexString, name, auth) },
        approve = { events += "approve:${it.hexString}"; approveError?.let { e -> throw e } },
        setSelfName = { g, n -> events += "name:${g.hexString}:$n" },
    )

    @Test fun normalGroupUsesOldFlow() = runTest {
        val r = join(reply("invited"), null).join("ABCDEFGH")
        assertEquals("invited", r!!.status)
        assertEquals(listOf("join:ABCDEFGH"), events)
    }

    @Test fun protectedGroupMarksFirstThenJoinsAsGroupIdentity() = runTest {
        val r = join(reply("protected", group = gid), reply("ok", group = gid, auth = "ab".repeat(100))).join("ABCDEFGH")
        // accepted right away: our own join is no message request
        assertEquals(listOf("join:ABCDEFGH", "protected:$gid", "gjoin:ABCDEFGH:$gid", "accept", "approve:$gid"), events)
        assertEquals("invited", r!!.status)
        assertEquals(gid, accepted!!.first)
        assertArrayEquals(ByteArray(100) { 0xab.toByte() }, accepted!!.third)
    }

    @Test fun aFailureAfterJoiningStillCountsAsJoined() = runTest {
        approveError = RuntimeException("400 from Snode")
        assertEquals("invited", join(reply("protected", group = gid), reply("ok", group = gid, auth = "ab".repeat(100))).join("ABCDEFGH")!!.status)
    }

    @Test fun aNetworkErrorIsNoAnswerNotACrash() = runTest {
        assertEquals(null, ProtectedJoin(join = { error("offline") }, gjoin = { _, _ -> null }, markProtected = {}, accept = { _, _, _ -> },
            approve = {}, setSelfName = { _, _ -> }).join("ABCDEFGH"))
    }

    @Test fun ownHashesAreRecognised() {
        assertTrue(ProtectedJoin.isOwnHash("grouplair-abab-1"))
        assertEquals(false, ProtectedJoin.isOwnHash("Zm9vYmFy"))
    }

    @Test fun takenIsReportedAndNothingAccepted() = runTest {
        val r = join(reply("protected", group = gid), reply("taken")).join("ABCDEFGH")
        assertEquals("taken", r!!.status)
        assertTrue("accept" !in events)
    }

    @Test fun ourNameIsSetAsSoonAsTheGroupIsKnownBeforeWaitingForTheBot() = runTest {
        join(reply("protected", group = gid), reply("ok", group = gid, auth = "ab".repeat(100))).join("ABCDEFGH", selfName = " Join G ")
        assertEquals(listOf("join:ABCDEFGH", "protected:$gid", "name:$gid:Join G", "gjoin:ABCDEFGH:$gid", "accept", "approve:$gid"), events)
    }

    @Test fun emptyNameIsNotSet() = runTest {
        join(reply("protected", group = gid), reply("taken")).join("ABCDEFGH", selfName = "  ")
        assertTrue(events.none { it.startsWith("name:") })
    }
}
