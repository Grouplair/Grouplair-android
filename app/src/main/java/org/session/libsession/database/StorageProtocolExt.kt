package org.session.libsession.database

import org.session.libsession.snode.OwnedSwarmAuth
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.toHexString

val StorageProtocol.userAuth: OwnedSwarmAuth?
    get() = getUserPublicKey()?.let { accountId ->
        getUserED25519KeyPair()?.let { keyPair ->
            OwnedSwarmAuth(
                accountId = AccountId(hexString = accountId),
                ed25519PublicKeyHex = keyPair.pubKey.data.toHexString(),
                ed25519PrivateKey = keyPair.secretKey.data
            )
        }
    }

/** Grouplair: auth for our vault swarm (encrypted list of protected groups), derived from the account key. */
val StorageProtocol.grouplairVaultAuth: OwnedSwarmAuth?
    get() = getUserED25519KeyPair()?.let { keyPair ->
        val vault = org.thoughtcrime.securesms.grouplair.GroupIdentity.vault(keyPair.secretKey.data)
        OwnedSwarmAuth(
            accountId = org.thoughtcrime.securesms.grouplair.GroupIdentity.accountId(vault),
            ed25519PublicKeyHex = vault.pubKey.data.toHexString(),
            ed25519PrivateKey = vault.secretKey.data
        )
    }
