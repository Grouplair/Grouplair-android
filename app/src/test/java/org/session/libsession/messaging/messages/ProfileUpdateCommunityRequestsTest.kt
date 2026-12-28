package org.session.libsession.messaging.messages

import org.junit.Assert.assertEquals
import org.junit.Test
import org.session.protos.SessionProtos
import org.thoughtcrime.securesms.database.model.RecipientSettings

/** "Community message requests" of someone else, as told by the messages they post. */
class ProfileUpdateCommunityRequestsTest {
    private fun update(blocks: Boolean, at: Long?) = ProfileUpdateHandler.Updates.create(
        SessionProtos.Content.newBuilder().apply {
            dataMessageBuilder.setBlocksCommunityMessageRequests(blocks)
            dataMessageBuilder.profileBuilder.setDisplayName("Name").apply { at?.let(::setLastUpdateSeconds) }
        }.build(), null)!!

    private fun blocks(vararg u: ProfileUpdateHandler.Updates) =
        u.fold(RecipientSettings()) { r, x -> ProfileUpdateHandler.applyToSettings(r, x) }.blocksCommunityMessagesRequests

    @Test fun turningItOnIsSeen() = assertEquals(false, blocks(update(true, 100), update(false, 200)))

    // e.g. an older message from another room of the same server that is fetched later
    @Test fun olderMessageDoesNotTurnItOffAgain() = assertEquals(false, blocks(update(false, 200), update(true, 100)))

    @Test fun sameProfileTimeStillUpdates() = assertEquals(false, blocks(update(true, 100), update(false, 100)))

    @Test fun sendersWithoutATimeStillUpdate() {
        assertEquals(false, blocks(update(true, null), update(false, null)))
        assertEquals(false, blocks(update(true, 100), update(false, null)))
    }
}
