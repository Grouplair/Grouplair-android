package org.thoughtcrime.securesms.notifications.background

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** One switch for the whole phone: with one per account, switching accounts turned the background back on. */
class BackgroundSwitchTest {
    @get:Rule val tmp = TemporaryFolder()
    private val file get() = File(tmp.root, "accounts/background")

    @Test fun onByDefault() = assertTrue(BackgroundSwitch(file).isOn)

    @Test fun staysOffForEveryAccountAndProcess() {
        BackgroundSwitch(file).set(false)
        assertFalse(BackgroundSwitch(file).isOn)
        BackgroundSwitch(file).adoptOldSetting(oldValue = true) // the next account, whose own old switch was still on
        assertFalse(BackgroundSwitch(file).isOn)
    }

    @Test fun oldPerAccountChoiceIsTakenOverOnce() {
        val s = BackgroundSwitch(file)
        s.adoptOldSetting(oldValue = false)
        assertFalse(s.isOn)
        s.set(true)
        s.adoptOldSetting(oldValue = false)
        assertTrue("a later choice is not undone", BackgroundSwitch(file).isOn)
    }

    @Test fun oldOnIsNotWrittenSoAnotherAccountCanStillBringItsOff() {
        val s = BackgroundSwitch(file)
        s.adoptOldSetting(oldValue = true)
        s.adoptOldSetting(oldValue = false)
        assertFalse(s.isOn)
    }

    @Test fun observersSeeTheChange() {
        val s = BackgroundSwitch(file)
        s.set(false)
        assertEquals(false, s.state.value)
    }
}
