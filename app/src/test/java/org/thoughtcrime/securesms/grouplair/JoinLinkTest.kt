package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JoinLinkTest {
    @Test fun codeFromAJoinLink() {
        assertEquals("ABCDEFGH", JoinLink.codeFrom("grouplair://join/abcd-efgh"))
        assertEquals("ABCDEFGH", JoinLink.codeFrom("grouplair://join/ABCDEFGH/"))
    }

    @Test fun anythingElseIsNoCode() {
        assertNull(JoinLink.codeFrom("grouplair://join/x"))
        assertNull(JoinLink.codeFrom("grouplair://other/ABCDEFGH"))
        assertNull(JoinLink.codeFrom("https://grouplair.com/join/ABCDEFGH"))
        assertNull(JoinLink.codeFrom("grouplair://join/"))
        assertNull(JoinLink.codeFrom(null))
    }

    @Test fun aBrokenLinkIsNoCodeAndNoCrash() {
        for (bad in listOf("%zz", "%", "ABCD%2", "%E0%A4%A")) assertNull(JoinLink.codeFrom("grouplair://join/$bad"))
    }
}
