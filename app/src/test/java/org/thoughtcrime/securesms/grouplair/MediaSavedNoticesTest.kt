package org.thoughtcrime.securesms.grouplair

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Test
import org.session.libsession.messaging.messages.control.DataExtractionNotification
import org.session.libsession.messaging.sending_receiving.MessageSender
import org.session.libsession.network.SnodeClock
import org.session.libsession.utilities.Address
import org.session.libsession.utilities.Address.Companion.toAddress
import org.thoughtcrime.securesms.preferences.PreferenceStorage

class MediaSavedNoticesTest {
    private val sender = mockk<MessageSender>(relaxed = true)
    private val person = ("05" + "a".repeat(64)).toAddress()
    private val group = ("03" + "b".repeat(64)).toAddress()

    private fun notices(on: Boolean): MediaSavedNotices {
        val prefs = mockk<PreferenceStorage> { every { get(MediaSavedNotices.ENABLED) } returns on }
        val clock = mockk<SnodeClock> { every { currentTimeMillis() } returns 1000L }
        return MediaSavedNotices(prefs, { sender }, clock)
    }

    private fun verifySent(times: Int) =
        verify(exactly = times) { sender.send(any<DataExtractionNotification>(), any<Address>()) }

    @Test fun `on sends in a private chat`() { notices(true).onSaved(person, true); verifySent(1) }
    @Test fun `off sends nothing`() { notices(false).onSaved(person, true); verifySent(0) }
    @Test fun `own media sends nothing`() { notices(true).onSaved(person, false); verifySent(0) }
    @Test fun `groups send nothing`() { notices(true).onSaved(group, true); verifySent(0) }
}
