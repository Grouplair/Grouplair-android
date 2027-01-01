package org.session.libsession.messaging.open_groups

import network.loki.messenger.libsession_util.ED25519
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Base64
import org.session.libsignal.utilities.IdPrefix

/** Checks the signature of a community message. */
class CommunitySignature(
    private val verify: (publicKey: ByteArray, signature: ByteArray, message: ByteArray) -> Boolean,
    /** Both Ed25519 keys that belong to an 05 ID (they differ in one bit). */
    private val ed25519KeysOf: (x25519PublicKey: ByteArray) -> List<ByteArray>,
) {
    fun isValid(senderHex: String, dataBase64: String, signatureBase64: String?): Boolean = try {
        val sender = AccountId(senderHex)
        val data = Base64.decode(dataBase64)
        val signature = Base64.decode(requireNotNull(signatureBase64))
        require(signature.size == 64)
        when (sender.prefix) {
            // A blinded ID is itself the key it signs with
            IdPrefix.BLINDED, IdPrefix.BLINDEDV2 -> verify(sender.pubKeyBytes, signature, data)
            IdPrefix.STANDARD -> {
                // Some clients sign with the X25519 key (XEd25519): the last bit of the signature then holds the sign of the key
                val plain = signature.copyOf().also { it[63] = (it[63].toInt() and 0x7f).toByte() }
                ed25519KeysOf(sender.pubKeyBytes).any { key -> verify(key, signature, data) || (!plain.contentEquals(signature) && verify(key, plain, data)) }
            }
            else -> false
        }
    } catch (e: Exception) {
        false
    }

    companion object {
        val Default = CommunitySignature(
            verify = { key, signature, message -> ED25519.verify(ed25519PublicKey = key, signature = signature, message = message) },
            ed25519KeysOf = { key -> ED25519.ed25519PubKeysFromCurve25519(key) },
        )
    }
}
