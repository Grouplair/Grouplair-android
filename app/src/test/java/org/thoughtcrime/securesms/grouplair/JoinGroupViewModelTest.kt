package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.session.libsignal.utilities.AccountId

@OptIn(ExperimentalCoroutinesApi::class)
class JoinGroupViewModelTest {
    private val main = UnconfinedTestDispatcher()
    private val gid = AccountId("03" + "ab".repeat(32))
    private val group = GrouplairGroup(id = 7, name = "AI Talk", joinCode = "ABCD2345", members = 4, gid = JoinedGroups.hash(gid.hexString))
    private val joined = MutableStateFlow(emptyMap<String, AccountId>())
    private var now = emptyMap<String, AccountId>()
    private val asked = mutableListOf<Pair<String, String>>()
    private var status: String? = "invited"

    @Before fun before() = Dispatchers.setMain(main)
    @After fun after() = Dispatchers.resetMain()

    private fun model(found: GrouplairGroup? = group) = JoinGroupViewModel(
        find = { found ?: error("404") },
        joinByCode = { code, name -> asked += code to name; status?.let { GrouplairProtocol.Reply(id = "x", ok = true, status = it, name = "Secret club") } },
        joinedGroups = { joined }, joinedNow = { now }, accountName = { "Emma" }, io = main)

    @Test fun showsTheGroupAndNeverJoinsByItself() {
        val vm = model().apply { open("ABCD2345") }
        assertEquals("AI Talk", vm.state.value.name)
        assertFalse(vm.state.value.canPickName)
        assertFalse(vm.state.value.finished)
        assertTrue(asked.isEmpty())
    }

    @Test fun joinThenChatOpensOnceItIsHere() {
        val vm = model().apply { open("ABCD2345"); join() }
        assertEquals(listOf("ABCD2345" to ""), asked)
        assertTrue(vm.state.value.finished)
        assertNull(vm.state.value.chat)
        joined.value = mapOf(group.gid to gid)
        assertEquals(gid, vm.state.value.chat)
        vm.join()
        assertEquals(1, asked.size)
    }

    @Test fun findsTheChatWithoutAChangeSignal() {
        val vm = model().apply { open("ABCD2345"); join() }
        assertNull(vm.state.value.chat)
        now = mapOf(group.gid to gid)
        main.scheduler.advanceTimeBy(1_100)
        assertEquals(gid, vm.state.value.chat)
    }

    @Test fun opensTheChatEvenWhileTheBotIsStillBusy() {
        val vm = JoinGroupViewModel(find = { group }, joinByCode = { _, _ -> kotlinx.coroutines.awaitCancellation() },
            joinedGroups = { joined }, joinedNow = { now }, accountName = { "Emma" }, io = main).apply { open("ABCD2345"); join() }
        assertTrue(vm.state.value.busy)
        now = mapOf(group.gid to gid)
        main.scheduler.advanceTimeBy(1_100)
        assertEquals(gid, vm.state.value.chat)
        assertTrue(vm.state.value.finished)
    }

    @Test fun alreadyAMemberGoesStraightToTheChat() {
        joined.value = mapOf(group.gid to gid)
        assertEquals(gid, model().apply { open("ABCD2345") }.state.value.chat)
    }

    @Test fun unlistedGroupCanStillBeJoinedWithAnotherName() {
        val vm = model(found = null).apply { open("ABCD2345") }
        assertFalse(vm.state.value.loading)
        assertTrue(vm.state.value.canPickName)
        vm.onSelfName("Em"); vm.join()
        assertEquals(listOf("ABCD2345" to "Em"), asked)
        assertEquals("Secret club", vm.state.value.name)
    }

    @Test fun failureCanBeTriedAgain() {
        status = null
        val vm = model().apply { open("ABCD2345"); join() }
        assertTrue(vm.state.value.answered)
        assertFalse(vm.state.value.finished)
        status = "invited"; vm.join()
        assertTrue(vm.state.value.finished)
    }

    @Test fun brokenLink() {
        val vm = model().apply { open(null); join() }
        assertFalse(vm.state.value.loading)
        assertTrue(asked.isEmpty())
    }
}
