package org.thoughtcrime.securesms.grouplair

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.session.libsession.messaging.sending_receiving.UnsupportedMessageDetection
import org.session.protos.SessionProtos

class GrouplairMarkerTest {

    private val content: SessionProtos.Content = SessionProtos.Content.newBuilder()
        .setDataMessage(SessionProtos.DataMessage.newBuilder().setBody("hi"))
        .setSigTimestamp(1234L)
        .build()

    @Test
    fun `mark then read returns features`() {
        val bytes = GrouplairMarker.mark(content).toByteArray()
        assertEquals(GrouplairMarker.ALL_FEATURES, GrouplairMarker.read(bytes))
    }

    @Test
    fun `marked content parses to the same message for other clients`() {
        val parsed = SessionProtos.Content.parseFrom(GrouplairMarker.mark(content).toByteArray())
        assertEquals("hi", parsed.dataMessage.body)
        assertEquals(1234L, parsed.sigTimestamp)
    }

    @Test
    fun `marked content is not an unknown content type`() {
        val bytes = GrouplairMarker.mark(content).toByteArray()
        assertFalse(UnsupportedMessageDetection.containsUnknownContentType(bytes))
    }

    @Test
    fun `content without data message is left unchanged`() {
        val receipt = SessionProtos.Content.newBuilder()
            .setReceiptMessage(SessionProtos.ReceiptMessage.newBuilder().setType(SessionProtos.ReceiptMessage.Type.READ).addTimestamp(1))
            .build()
        assertEquals(receipt.toByteArray().toList(), GrouplairMarker.mark(receipt).toByteArray().toList())
    }

    @Test
    fun `VIP payload survives next to status and features`() {
        val sig = ByteArray(64) { it.toByte() }
        val bytes = GrouplairMarker.mark(content, status = 8, vip = VipPayload(1_800_000_000, sig, 7, 0xC993FF)).toByteArray()
        val vip = GrouplairMarker.readVip(bytes)!!
        assertEquals(1_800_000_000L, vip.exp)
        assertEquals(7 to 0xC993FF, vip.style to vip.color)
        assertEquals(sig.toList(), vip.sig.toList())
        assertNull(vip.ownerSig)
        val owner = GrouplairMarker.readVip(GrouplairMarker.mark(content, vip = VipPayload(1, sig, 0, 0, sig.reversedArray(), 2)).toByteArray())!!
        assertEquals(sig.reversed(), owner.ownerSig!!.toList())
        assertEquals(2, owner.label)
        assertEquals(8, GrouplairMarker.readStatus(bytes))
        assertEquals(GrouplairMarker.ALL_FEATURES, GrouplairMarker.read(bytes))
        assertEquals("hi", SessionProtos.Content.parseFrom(bytes).dataMessage.body)
        assertNull(GrouplairMarker.readVip(GrouplairMarker.mark(content).toByteArray()))
    }

    @Test
    fun `message look travels outside the text`() {
        val look = MessageLook(4, 1, listOf(LookSpan(TextEffect.RAINBOW.id, 0, 2)))
        val bytes = GrouplairMarker.mark(content, look = look).toByteArray()
        assertEquals(look, GrouplairMarker.readLook(bytes))
        assertEquals("hi", SessionProtos.Content.parseFrom(bytes).dataMessage.body)
        assertNull(GrouplairMarker.readLook(GrouplairMarker.mark(content).toByteArray()))
    }

    @Test
    fun `content without marker reads null`() {
        assertNull(GrouplairMarker.read(content.toByteArray()))
    }

    @Test
    fun `corrupt marker is ignored`() {
        // data message field 1 with a body, then field 7001 claiming 50 bytes that are not there
        val dm = SessionProtos.DataMessage.newBuilder().setBody("hi").build().toByteArray() +
            byteArrayOf(0xCA.toByte(), 0xB5.toByte(), 0x03, 50)
        val bytes = byteArrayOf(0x0A, dm.size.toByte()) + dm
        assertNull(GrouplairMarker.read(bytes))
    }

    @Test
    fun `double marker reads the last one`() {
        val once = GrouplairMarker.mark(content, features = 1L)
        val twice = GrouplairMarker.mark(once, features = 3L)
        assertEquals(3L, GrouplairMarker.read(twice.toByteArray()))
    }

    @Test
    fun `status round trips next to the features`() {
        val c = SessionProtos.Content.newBuilder().setDataMessage(SessionProtos.DataMessage.newBuilder().setBody("hi")).build()
        val bytes = GrouplairMarker.mark(c, status = 5).toByteArray()
        assertEquals(5, GrouplairMarker.readStatus(bytes))
        assertEquals(GrouplairMarker.ALL_FEATURES, GrouplairMarker.read(bytes))
        assertEquals("hi", SessionProtos.Content.parseFrom(bytes).dataMessage.body)
        assertEquals(0, GrouplairMarker.readStatus(GrouplairMarker.mark(c).toByteArray()))
        assertEquals(0, GrouplairMarker.readStatus(c.toByteArray()))
        assertEquals(0, GrouplairMarker.readStatus(byteArrayOf(10, 127, 1)))
    }
}
