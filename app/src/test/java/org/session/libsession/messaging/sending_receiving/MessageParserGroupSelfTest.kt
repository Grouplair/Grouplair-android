package org.session.libsession.messaging.sending_receiving

import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.grouplair.GroupSelf

class MessageParserGroupSelfTest {
    private val me = AccountId("05" + "aa".repeat(32))
    private val derived = AccountId("05" + "bb".repeat(32))
    private val protectedGroup = AccountId("03" + "01".repeat(32))
    private val normalGroup = AccountId("03" + "02".repeat(32))

    private val parser = MessageParser(
        configFactory = mockk(relaxed = true),
        storage = mockk(relaxed = true),
        snodeClock = mockk(relaxed = true),
        proBackendConfig = { mockk() },
        proDatabase = mockk(relaxed = true),
        grouplairUsers = mockk(relaxed = true),
        vipLooks = mockk(relaxed = true), messageLooks = mockk(relaxed = true),
        statusEmojis = mockk(relaxed = true),
        groupSelf = GroupSelf(accountId = { me }, derivedId = { derived }, isProtected = { it == protectedGroup }),
    )

    @Test fun ownDerivedIdCountsAsSelfInProtectedGroup() =
        assertEquals(listOf(derived), parser.extraSelfIdsForGroup(protectedGroup))

    @Test fun noExtraSelfIdsInNormalGroup() =
        assertEquals(emptyList<AccountId>(), parser.extraSelfIdsForGroup(normalGroup))
}
