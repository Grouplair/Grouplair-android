package org.thoughtcrime.securesms.sucsession

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Upstream bug #897: `textAutoComplete` tells the keyboard the app shows its own completions,
 * so many keyboards turn their word suggestions off. The message box must ask for autocorrect instead.
 */
class InputBarKeyboardTest {
    private val layout = File("src/main/res/layout/view_input_bar.xml").readText()
    private val inputType = Regex("""android:inputType="([^"]+)"""").find(layout)!!.groupValues[1].split("|")

    @Test fun noAppProvidedCompletions() = assertFalse(inputType.contains("textAutoComplete"))
    @Test fun keyboardMayAutocorrect() = assertTrue(inputType.contains("textAutoCorrect"))
}
