package org.session.libsession.messaging.messages

import org.junit.Assert.assertEquals
import org.junit.Test
import org.session.protos.SessionProtos
import org.thoughtcrime.securesms.database.model.RecipientSettings

class ProfileUpdateNameTest {
    private fun update(name: String, at: Long?) = ProfileUpdateHandler.Updates.create(
        SessionProtos.Content.newBuilder().apply {
            dataMessageBuilder.profileBuilder.setDisplayName(name).apply { at?.let(::setLastUpdateSeconds) }
        }.build(), null)!!

    private fun names(vararg u: ProfileUpdateHandler.Updates) =
        u.fold(RecipientSettings()) { r, x -> ProfileUpdateHandler.applyToSettings(r, x) }.name

    @Test fun newerNameWins() = assertEquals("New", names(update("Old", 100), update("New", 200)))

    @Test fun olderMessageDoesNotPutTheOldNameBack() = assertEquals("New", names(update("New", 200), update("Old", 100)))

    @Test fun sendersWithoutATimeStillUpdate() {
        assertEquals("New", names(update("Old", null), update("New", null)))
        assertEquals("New", names(update("Old", 0), update("New", 0)))
    }
}
