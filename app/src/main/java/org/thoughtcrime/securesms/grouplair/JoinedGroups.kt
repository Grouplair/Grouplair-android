package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import org.session.libsession.utilities.UserConfigType
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.userConfigsChanged
import org.session.libsession.utilities.withUserConfigs
import org.session.libsignal.utilities.AccountId
import java.security.MessageDigest
import java.util.EnumSet
import javax.inject.Inject

/**
 * Which listed groups we are already in. The search server sends a hash of each group's ID; only someone who knows the
 * ID, so a member, can match it, and the server doesn't learn which groups we are in.
 */
class JoinedGroups @Inject constructor(private val configFactory: ConfigFactoryProtocol) {
    fun now(): Map<String, AccountId> = configFactory.withUserConfigs { c ->
        c.userGroups.allClosedGroupInfo().filterNot { it.kicked || it.destroyed }
            .associate { hash(it.groupAccountId) to AccountId(it.groupAccountId) }
    }

    fun changes(): Flow<Map<String, AccountId>> =
        configFactory.userConfigsChanged(EnumSet.of(UserConfigType.USER_GROUPS)).map { }.onStart { emit(Unit) }.map { now() }

    companion object {
        fun hash(groupId: String): String = MessageDigest.getInstance("SHA-256")
            .digest("grouplair-listing-v1${groupId.lowercase()}".toByteArray())
            .joinToString("") { "%02x".format(it) }.take(24)
    }
}
