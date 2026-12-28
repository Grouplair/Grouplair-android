package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.Curve25519
import network.loki.messenger.libsession_util.ED25519
import network.loki.messenger.libsession_util.Hash
import network.loki.messenger.libsession_util.util.KeyPair
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Hex
import org.session.libsignal.utilities.IdPrefix

/**
 * Per-group derived identity for protected Grouplair groups (spec 2026-11-29 §2):
 * seed_g = BLAKE2b-256(key = account Ed25519 seed (first 32 bytes of the secret key),
 *                      msg = "grouplair-gid-v1" || group 03-pubkey bytes) -> Ed25519 keypair -> 05 ID.
 */
class GroupIdentityDeriver(
    private val hash32: (msg: ByteArray, key: ByteArray) -> ByteArray,
    private val edFromSeed: (seed: ByteArray) -> KeyPair,
    private val x25519FromEd: (edPub: ByteArray) -> ByteArray,
    private val sign: (msg: ByteArray, edSecret: ByteArray) -> ByteArray,
) {
    fun derive(accountEd25519SecretKey: ByteArray, groupId: AccountId): KeyPair {
        val accountSeed = accountEd25519SecretKey.copyOfRange(0, 32)
        return edFromSeed(hash32(DOMAIN.toByteArray() + Hex.fromStringCondensed(groupId.hexString), accountSeed))
    }

    /** Key of the "vault": the swarm holding our encrypted list of protected groups (spec §4). */
    fun vault(accountEd25519SecretKey: ByteArray): KeyPair =
        edFromSeed(hash32(VAULT_DOMAIN.toByteArray(), accountEd25519SecretKey.copyOfRange(0, 32)))

    fun accountId(edKeyPair: KeyPair): AccountId = AccountId(IdPrefix.STANDARD, x25519FromEd(edKeyPair.pubKey.data))

    /** Proof for the bot that [realId] owns our identity in [groupId]: signature over domain + group + member + realId. */
    fun proof(accountEd25519SecretKey: ByteArray, groupId: AccountId, realId: String): GroupIdentityProof {
        val kp = derive(accountEd25519SecretKey, groupId)
        val member = accountId(kp).hexString
        val sig = sign((PROOF_DOMAIN + groupId.hexString + member + realId).toByteArray(), kp.secretKey.data)
        return GroupIdentityProof(member = member, memberEd = Hex.toStringCondensed(kp.pubKey.data), sig = Hex.toStringCondensed(sig))
    }

    companion object {
        const val DOMAIN = "grouplair-gid-v1"
        const val PROOF_DOMAIN = "grouplair-member-v1"
        const val VAULT_DOMAIN = "grouplair-vault-v1"
    }
}

data class GroupIdentityProof(val member: String, val memberEd: String, val sig: String)

object GroupIdentity {
    private val deriver = GroupIdentityDeriver(
        hash32 = { msg, key -> Hash.hash32(msg, key) },
        edFromSeed = { seed -> ED25519.generate(seed) },
        x25519FromEd = { pub -> Curve25519.pubKeyFromED25519(pub) },
        sign = { msg, sk -> ED25519.sign(message = msg, ed25519PrivateKey = sk) },
    )

    fun derive(accountEd25519SecretKey: ByteArray, groupId: AccountId): KeyPair = deriver.derive(accountEd25519SecretKey, groupId)
    fun accountId(edKeyPair: KeyPair): AccountId = deriver.accountId(edKeyPair)
    fun vault(accountEd25519SecretKey: ByteArray): KeyPair = deriver.vault(accountEd25519SecretKey)
    fun vaultId(accountEd25519SecretKey: ByteArray): AccountId = accountId(vault(accountEd25519SecretKey))
    fun selfId(accountEd25519SecretKey: ByteArray, groupId: AccountId): AccountId = accountId(derive(accountEd25519SecretKey, groupId))
    fun proof(accountEd25519SecretKey: ByteArray, groupId: AccountId, realId: String): GroupIdentityProof =
        deriver.proof(accountEd25519SecretKey, groupId, realId)
}
