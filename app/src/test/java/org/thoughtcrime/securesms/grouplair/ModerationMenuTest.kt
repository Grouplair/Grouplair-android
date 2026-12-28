package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.thoughtcrime.securesms.grouplair.ModerationMenu.Option

class ModerationMenuTest {
    private val all = listOf("delete", "warn", "timeout", "untimeout", "mute_member", "unmute_member", "kick", "ban",
        "mute_group", "unmute_group", "sleep", "wake")

    @Test fun adminOnSomeoneElsesMessage() {
        assertEquals(
            listOf(Option.DELETE, Option.WARN, Option.TIMEOUT_30M, Option.TIMEOUT_2H, Option.TIMEOUT_1D, Option.MUTE, Option.KICK, Option.BAN),
            ModerationMenu.messageOptions(all, incoming = true, hasHash = true)
        )
    }

    @Test fun ownMessageOnlyDelete() =
        assertEquals(listOf(Option.DELETE), ModerationMenu.messageOptions(all, incoming = false, hasHash = true))

    @Test fun noHashNoDelete() =
        assertEquals(false, ModerationMenu.messageOptions(all, incoming = true, hasHash = false).contains(Option.DELETE))

    @Test fun moderatorWithLimitedPerms() =
        assertEquals(listOf(Option.DELETE, Option.WARN), ModerationMenu.messageOptions(listOf("delete", "warn"), incoming = true, hasHash = true))

    @Test fun nothingAllowedNothingShown() =
        assertEquals(emptyList<Option>(), ModerationMenu.messageOptions(emptyList(), incoming = true, hasHash = true))

    @Test fun groupOptions() =
        assertEquals(listOf(Option.MUTE_GROUP, Option.UNMUTE_GROUP, Option.SLEEP, Option.WAKE), ModerationMenu.groupOptions(all))

    @Test fun requestFields() {
        assertEquals(ModerationMenu.Request("timeout", minutes = 120), ModerationMenu.request(Option.TIMEOUT_2H))
        assertEquals(ModerationMenu.Request("mute_member"), ModerationMenu.request(Option.MUTE))
        assertEquals(true, Option.BAN.needsConfirm && Option.KICK.needsConfirm && !Option.WARN.needsConfirm)
    }

    @Test fun resultTexts() {
        assertEquals(R.string.sucsession_mod_done, ModerationMenu.resultText("done"))
        assertEquals(R.string.sucsession_mod_denied, ModerationMenu.resultText("denied"))
        assertEquals(R.string.sucsession_mod_not_admin, ModerationMenu.resultText("not_admin"))
        assertEquals(R.string.sucsession_mod_protected, ModerationMenu.resultText("protected"))
        assertEquals(R.string.sucsession_join_timeout, ModerationMenu.resultText(null))
        assertEquals(R.string.sucsession_join_error, ModerationMenu.resultText("error"))
    }
}
