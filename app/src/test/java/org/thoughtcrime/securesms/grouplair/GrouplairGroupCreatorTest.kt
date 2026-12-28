package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsignal.utilities.AccountId

class GrouplairGroupCreatorTest {
    private val selfNames = mutableListOf<String?>()
    private val gid = AccountId("03" + "ab".repeat(32))
    private val bot = AccountId(GrouplairProtocol.BOT_ID)
    private val events = mutableListOf<String>()
    private val proof = GroupIdentityProof(member = "05" + "bb".repeat(32), memberEd = "ee".repeat(32), sig = "51")

    private fun reply(status: String, code: String = "") =
        GrouplairProtocol.Reply(id = "x", ok = status == "ok", status = status, name = "", joinCode = code)

    private fun creator(gregister: List<GrouplairProtocol.Reply?> = listOf(reply("ok", "JXNS2345")),
                        publish: GrouplairProtocol.Reply? = reply("published", "JXNS2345"),
                        oregister: List<GrouplairProtocol.Reply?> = listOf(reply("ok", "OPEN2345"))): GrouplairGroupCreator {
        val gregisterReplies = ArrayDeque(gregister)
        val oregisterReplies = ArrayDeque(oregister)
        return GrouplairGroupCreator(
            createGroup = { name, _, members, protectedGroup, selfName -> events += "create:$name:${members.size}:$protectedGroup"; selfNames += selfName; gid },
            promote = { g, m -> events += "promote:${g == gid}:${m == bot}" },
            proofFor = { proof },
            gregister = { _, p -> events += "gregister:${p.member == proof.member}"; gregisterReplies.removeFirst() },
            publish = { _, member -> events += "publish:${member?.let { it == proof.member } ?: "none"}"; publish },
            oregister = { g -> events += "oregister:${g == gid}"; oregisterReplies.removeFirst() },
            retryDelayMs = 0,
        )
    }

    @Test fun passesOurNameInTheGroup() = kotlinx.coroutines.test.runTest {
        creator().createGrouplairGroup("Cats", "All about cats", public = false, selfName = "Spike G") { _, _ -> }
        org.junit.Assert.assertEquals(listOf<String?>("Spike G"), selfNames)
    }

    @Test fun privateGrouplairGroupRegistersAndDoesNotPublish() = runTest {
        val out = creator().createGrouplairGroup("Cats", "All about cats", public = false) { _, _ -> }
        assertEquals(listOf("create:Cats:1:true", "promote:true:true", "gregister:true"), events)
        assertEquals("JXNS2345", out.joinCode)
        assertNull(out.publishReply)
    }

    @Test fun publicGrouplairGroupPublishesAsGroupIdentity() = runTest {
        val out = creator().createGrouplairGroup("Cats", "All about cats", public = true) { _, _ -> }
        assertEquals("publish:true", events.last())
        assertEquals("published", out.publishReply?.status)
        assertEquals("JXNS2345", out.joinCode)
    }

    @Test fun gregisterIsRetriedWhileTheBotIsNotAdminYet() = runTest {
        val out = creator(gregister = listOf(reply("not_admin"), reply("denied"), reply("ok", "ABCD2345")))
            .createGrouplairGroup("Cats", "All about cats", public = false) { _, _ -> }
        assertEquals(3, events.count { it.startsWith("gregister") })
        assertEquals("ABCD2345", out.joinCode)
    }

    // 2026-12-15: own ID groups (classic group with the bot as admin, real IDs)
    @Test fun ownIdGroupIsNotProtectedAndPromotesTheBot() = runTest {
        creator().createOwnIdGroup("Cats", "All about cats", public = false) { _, _ -> }
        assertEquals(listOf("create:Cats:1:false", "promote:true:true", "oregister:true"), events)
    }

    @Test fun privateOwnIdGroupGetsItsJoinCodeFromOregister() = runTest {
        val out = creator().createOwnIdGroup("Cats", "All about cats", public = false) { _, _ -> }
        assertEquals("OPEN2345", out.joinCode)
        assertNull(out.publishReply)
    }

    @Test fun oregisterIsRetriedWhileTheBotIsNotAdminYet() = runTest {
        val out = creator(oregister = listOf(reply("not_admin"), reply("denied"), reply("ok", "ABCD2345")))
            .createOwnIdGroup("Cats", "All about cats", public = false) { _, _ -> }
        assertEquals(3, events.count { it.startsWith("oregister") })
        assertEquals("ABCD2345", out.joinCode)
    }

    @Test fun publicOwnIdGroupPublishesWithoutGroupIdentity() = runTest {
        val out = creator().createOwnIdGroup("Cats", "All about cats", public = true) { _, _ -> }
        assertEquals(listOf("create:Cats:1:false", "promote:true:true", "publish:none"), events)
        assertEquals("JXNS2345", out.joinCode)
        assertEquals("published", out.publishReply?.status)
    }
}
