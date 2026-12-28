package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.session.libsignal.utilities.AccountId

class GroupSelfTest {
    private val me = AccountId("05" + "aa".repeat(32))
    private val protectedGroup = AccountId("03" + "01".repeat(32))
    private val normalGroup = AccountId("03" + "02".repeat(32))
    private val derived = AccountId("05" + "bb".repeat(32))
    private val self = GroupSelf(
        accountId = { me },
        derivedId = { gid -> if (gid == protectedGroup) derived else error("derived for normal group") },
        isProtected = { it == protectedGroup },
    )

    @Test fun selfIdIsDerivedInProtectedGroup() = assertEquals(derived, self.selfId(protectedGroup))

    @Test fun selfIdIsAccountIdInNormalGroup() = assertEquals(me, self.selfId(normalGroup))

    @Test fun isSelfRecognisesOwnIdPerGroup() {
        assertTrue(self.isSelf(protectedGroup, derived.hexString))
        assertTrue(self.isSelf(normalGroup, me.hexString))
        assertFalse(self.isSelf(protectedGroup, me.hexString))
        assertFalse(self.isSelf(normalGroup, derived.hexString))
    }

    @Test fun noUserMeansNoSelf() {
        val loggedOut = GroupSelf(accountId = { null }, derivedId = { null }, isProtected = { true })
        assertNull(loggedOut.selfId(protectedGroup))
        assertFalse(loggedOut.isSelf(protectedGroup, derived.hexString))
    }

    @Test fun isSelfSenderInThreadCoversDerivedIdInProtectedGroupThread() {
        assertTrue(self.isSelfSender(org.session.libsession.utilities.Address.Group(protectedGroup), derived.hexString))
        assertTrue(self.isSelfSender(org.session.libsession.utilities.Address.Group(normalGroup), me.hexString))
        assertTrue(self.isSelfSender(org.session.libsession.utilities.Address.Standard(AccountId("05" + "cc".repeat(32))), me.hexString))
        assertFalse(self.isSelfSender(org.session.libsession.utilities.Address.Standard(AccountId("05" + "cc".repeat(32))), derived.hexString))
        assertFalse(self.isSelfSender(org.session.libsession.utilities.Address.Group(normalGroup), derived.hexString))
    }
}
