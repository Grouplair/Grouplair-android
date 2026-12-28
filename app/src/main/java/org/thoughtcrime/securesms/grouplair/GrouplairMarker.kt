package org.thoughtcrime.securesms.grouplair

import com.google.protobuf.CodedInputStream
import com.google.protobuf.CodedOutputStream
import com.google.protobuf.WireFormat
import org.session.protos.SessionProtos
import java.io.ByteArrayOutputStream

/**
 * Invisible "sent by Grouplair" marker, so Grouplair apps can show each other's Pro features.
 *
 * Lives as unknown field [FIELD] INSIDE `DataMessage`, never at the top level of `Content`: official
 * clients flag unknown top-level fields above 18 as a newer message type (UnsupportedMessageDetection)
 * but ignore unknown nested fields. Payload: field 1 = version (1), field 2 = feature bits
 * (bit0 longer messages, bit1 animated display picture, bit2 badge), field 3 = [StatusEmoji] id (absent = none),
 * field 4 = [VipPayload] of a VIP: 1 expiry, 2 signature, 3 style, 4 colour,
 * 5 owner signature, 7 profile label (only the owner of Grouplair). Field 6 = [MessageLook] as JSON (owner and official bot only).
 */
object GrouplairMarker {
    const val FIELD = 7001
    const val FEATURE_LONG_MESSAGES = 1L
    const val FEATURE_ANIMATED_AVATAR = 2L
    const val FEATURE_BADGE = 4L
    const val ALL_FEATURES: Long = FEATURE_LONG_MESSAGES or FEATURE_ANIMATED_AVATAR or FEATURE_BADGE

    private const val DATA_MESSAGE_FIELD = 1
    private const val VERSION = 1
    private const val FEATURES_FIELD = 2
    private const val STATUS_FIELD = 3
    private const val VIP_FIELD = 4
    private const val LOOK_FIELD = 6

    /** Adds the marker to the data message, if there is one; other content is returned unchanged. */
    fun mark(content: SessionProtos.Content, features: Long = ALL_FEATURES, status: Int = 0,
             vip: VipPayload? = null, look: MessageLook? = null): SessionProtos.Content {
        if (!content.hasDataMessage()) return content

        val payload = ByteArrayOutputStream().also { out ->
            CodedOutputStream.newInstance(out).apply {
                writeInt32(1, VERSION)
                writeInt64(2, features)
                if (status > 0) writeInt32(STATUS_FIELD, status)
                vip?.let { writeByteArray(VIP_FIELD, encode(it)) }
                look?.toJson()?.toByteArray()?.takeIf { it.size <= MessageLook.MAX_BYTES }?.let { writeByteArray(LOOK_FIELD, it) }
                flush()
            }
        }.toByteArray()

        val marker = ByteArrayOutputStream().also { out ->
            CodedOutputStream.newInstance(out).apply {
                writeByteArray(FIELD, payload)
                flush()
            }
        }.toByteArray()

        val dataMessage = SessionProtos.DataMessage.parseFrom(content.dataMessage.toByteArray() + marker)
        return content.toBuilder().setDataMessage(dataMessage).build()
    }

    /** Maps marker bits to the Session Pro feature set used by the rest of the app. */
    fun toProFeatures(features: Long): Set<network.loki.messenger.libsession_util.protocol.ProFeature> = buildSet {
        if (features and FEATURE_LONG_MESSAGES != 0L) add(network.loki.messenger.libsession_util.protocol.ProMessageFeature.HIGHER_CHARACTER_LIMIT)
        if (features and FEATURE_ANIMATED_AVATAR != 0L) add(network.loki.messenger.libsession_util.protocol.ProProfileFeature.ANIMATED_AVATAR)
        if (features and FEATURE_BADGE != 0L) add(network.loki.messenger.libsession_util.protocol.ProProfileFeature.PRO_BADGE)
    }

    /** The marker's feature bits from serialised `Content`, or null when absent or malformed. */
    fun read(contentPlaintext: ByteArray): Long? = readField(contentPlaintext, FEATURES_FIELD)

    /** The sender's [StatusEmoji] id, 0 when there is none (or no marker). */
    fun readStatus(contentPlaintext: ByteArray): Int =
        readField(contentPlaintext, STATUS_FIELD)?.takeIf { it in 1..Int.MAX_VALUE }?.toInt() ?: 0

    /** The sender's VIP payload (not verified yet), null when absent or malformed. */
    fun readVip(contentPlaintext: ByteArray): VipPayload? = try {
        var vip: ByteArray? = null
        payloadOf(contentPlaintext)?.let { p -> forEachLengthDelimited(p, VIP_FIELD) { vip = it } }
        vip?.let { v ->
            var sig: ByteArray? = null
            forEachLengthDelimited(v, 2) { sig = it }
            var ownerSig: ByteArray? = null
            forEachLengthDelimited(v, 5) { ownerSig = it }
            VipPayload(readVarint(v, 1)!!, sig!!, readVarint(v, 3)?.toInt() ?: 0, (readVarint(v, 4)?.toInt() ?: 0) and 0xFFFFFF, ownerSig,
                readVarint(v, 7)?.toInt() ?: 0)
        }
    } catch (e: Exception) {
        null
    }

    /** The message's look; the caller must check that the sender may use one. */
    fun readLook(contentPlaintext: ByteArray): MessageLook? = try {
        var look: ByteArray? = null
        payloadOf(contentPlaintext)?.let { p -> forEachLengthDelimited(p, LOOK_FIELD) { look = it } }
        MessageLook.parse(look)
    } catch (e: Exception) {
        null
    }

    private fun encode(vip: VipPayload): ByteArray = ByteArrayOutputStream().also { out ->
        CodedOutputStream.newInstance(out).apply {
            writeInt64(1, vip.exp)
            writeByteArray(2, vip.sig)
            writeInt32(3, vip.style)
            writeInt32(4, vip.color)
            vip.ownerSig?.let { writeByteArray(5, it) }
            if (vip.label > 0) writeInt32(7, vip.label)
            flush()
        }
    }.toByteArray()

    private fun payloadOf(contentPlaintext: ByteArray): ByteArray? {
        var payload: ByteArray? = null
        forEachLengthDelimited(contentPlaintext, DATA_MESSAGE_FIELD) { dataMessage ->
            forEachLengthDelimited(dataMessage, FIELD) { payload = it }
        }
        return payload
    }

    private fun readField(contentPlaintext: ByteArray, field: Int): Long? = try {
        payloadOf(contentPlaintext)?.let { readVarint(it, field) }
    } catch (e: Exception) {
        null
    }

    private fun readVarint(payload: ByteArray, field: Int): Long? {
        val input = CodedInputStream.newInstance(payload)
        var value: Long? = null
        while (true) {
            val tag = input.readTag()
            if (tag == 0) break
            if (WireFormat.getTagFieldNumber(tag) == field && WireFormat.getTagWireType(tag) == WireFormat.WIRETYPE_VARINT) {
                value = input.readInt64()
            } else {
                input.skipField(tag)
            }
        }
        return value
    }

    private inline fun forEachLengthDelimited(data: ByteArray, field: Int, block: (ByteArray) -> Unit) {
        val input = CodedInputStream.newInstance(data)
        while (true) {
            val tag = input.readTag()
            if (tag == 0) break
            if (WireFormat.getTagFieldNumber(tag) == field &&
                WireFormat.getTagWireType(tag) == WireFormat.WIRETYPE_LENGTH_DELIMITED
            ) {
                block(input.readByteArray())
            } else {
                input.skipField(tag)
            }
        }
    }
}
