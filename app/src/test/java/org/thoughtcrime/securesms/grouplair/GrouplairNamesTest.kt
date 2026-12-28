package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.thoughtcrime.securesms.api.error.UnhandledStatusCodeException
import java.io.IOException

class GrouplairNamesTest {
    private val vipUser = "05" + "3a".repeat(32)
    private val paths = mutableListOf<String>()
    private val names = GrouplairNames(fetch = { path -> paths += path; if (path == "name?n=zero") vipUser else null })

    @Test fun resolvesWithOrWithoutAtAnyCase() = runTest {
        assertEquals(vipUser, names.resolve("@Zero")?.hexString)
        assertEquals(vipUser, names.resolve(" zero ")?.hexString)
        assertEquals(listOf("name?n=zero", "name?n=zero"), paths)
    }

    @Test fun officialAccountIsFoundByItsDisplayName() {
        for (n in listOf("Grouplair", "@grouplair", "Grouplair.com")) assertEquals("grouplair", GrouplairNames.normalize(n))
        assertNull(GrouplairNames.normalize("other.com"))
    }

    @Test fun invalidNamesNeverHitTheServer() = runTest {
        assertNull(names.resolve("ab"))
        assertNull(names.resolve("bad-name"))
        assertNull(names.resolve("x".repeat(33)))
        assertEquals(emptyList<String>(), paths)
    }

    @Test fun unknownNameIsNull() = runTest {
        assertNull(names.resolve("nobody"))
    }

    @Test fun garbageFromTheServerIsNull() = runTest {
        val bad = GrouplairNames(fetch = { "not-an-id" })
        assertNull(bad.resolve("zero"))
    }

    @Test fun onlyAClear404MeansNobodyHasThisName() = runTest {
        fun failing(e: Exception) = GrouplairNames(fetch = { throw e })
        val notFound = UnhandledStatusCodeException(404, "grouplair")
        assertNull(failing(notFound).lookup("nobody"))
        assertNull(failing(RuntimeException("wrapped", notFound)).lookup("nobody"))
        for (bad in listOf(failing(UnhandledStatusCodeException(500, "grouplair")), failing(RuntimeException("offline")),
            GrouplairNames(fetch = { "not-an-id" }))) {
            assertTrue(runCatching { bad.lookup("zero") }.exceptionOrNull() is IOException)
            assertNull(bad.resolve("zero"))
        }
        assertEquals(vipUser, names.lookup("zero")?.hexString)
        assertNull(names.lookup("official-name"))
    }

    @Test fun aHangingOrFailingPathIsRetriedOverAnother() = runTest {
        var calls = 0
        val start = testScheduler.currentTime      // the clock is shared with other test classes
        val hangs = GrouplairNames(fetch = { if (++calls == 1) kotlinx.coroutines.awaitCancellation() else vipUser })
        assertEquals(vipUser, hangs.lookup("zero")?.hexString)
        assertEquals(2, calls)
        assertEquals(6_000L, testScheduler.currentTime - start)
        calls = 0
        val fails = GrouplairNames(fetch = { if (++calls < 4) throw RuntimeException("path") else vipUser })
        assertEquals(vipUser, fails.lookup("zero")?.hexString)
        assertEquals(4, calls)
    }

    @Test fun vipViewShowsRealId() {
        assertEquals("Admin · $vipUser", GrouplairVipView.subtitle("Admin", vipUser))
        assertEquals("", GrouplairVipView.subtitle("", null))
    }
}
