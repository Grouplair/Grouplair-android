package org.thoughtcrime.securesms.accounts

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AppLockTest {
    @get:Rule val tmp = TemporaryFolder()
    private fun lock(own: Boolean = false) = AppLock(tmp.root) { own }
    private fun slotPrefs(slot: String, on: Boolean) = File(AccountSlots.slotDir(tmp.root, slot), "shared_prefs/x_preferences.xml").apply {
        parentFile!!.mkdirs()
        writeText("<map>\n    <boolean name=\"pref_android_screen_lock\" value=\"$on\" />\n    <boolean name=\"other\" value=\"true\" />\n</map>")
    }

    @Test fun offWhenNobodyHadIt() { slotPrefs("s1", false); assertFalse(lock().isOn()) }
    @Test fun onWhenThisAccountHadIt() = assertTrue(lock(own = true).isOn())
    @Test fun onWhenAnotherAccountHadIt() { slotPrefs("s2", true); assertTrue(lock().isOn()) }
    @Test fun theChoiceCountsForEveryAccount() { lock(own = true).set(false); assertFalse(lock(own = true).isOn()); lock().set(true); assertTrue(lock().isOn()) }
    @Test fun staysAfterSwitching() {
        slotPrefs("s1", false); File(tmp.root, "shared_prefs").mkdirs()
        lock().set(true); AccountSwitcher(tmp.root).switchTo("s1"); assertTrue(lock().isOn())
    }
    @Test fun forgottenOnlyWithTheLastAccount() {
        slotPrefs("s1", false); lock().set(true)
        lock().forgetIfOnlyAccount(); assertTrue(lock().isOn())
        AccountSlots.slotDir(tmp.root, "s1").deleteRecursively()
        lock().forgetIfOnlyAccount(); assertFalse(lock().isOn())
    }
}
