package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.MutableUserGroupsConfig
import network.loki.messenger.libsession_util.util.BaseCommunityInfo
import network.loki.messenger.libsession_util.util.Bytes
import network.loki.messenger.libsession_util.util.ConfigPush
import network.loki.messenger.libsession_util.util.GroupInfo

/** In-memory stand-in for libsession's UserGroupsConfig (natives don't load in JVM tests); closed groups only. */
class FakeUserGroupsConfig(val label: String) : MutableUserGroupsConfig {
    val closed = linkedMapOf<String, GroupInfo.ClosedGroupInfo>()
    var pushes = 0
    private var dirtyFlag = false

    private fun newInfo(id: String) = GroupInfo.ClosedGroupInfo(id, null, null, 0, false, "", false, false, 0)

    override fun getCommunityInfo(baseUrl: String, room: String): GroupInfo.CommunityGroupInfo? = null
    override fun getLegacyGroupInfo(accountId: String): GroupInfo.LegacyGroupInfo? = null
    override fun getClosedGroup(accountId: String) = closed[accountId]
    override fun sizeCommunityInfo() = 0L
    override fun sizeLegacyGroupInfo() = 0L
    override fun sizeClosedGroup() = closed.size.toLong()
    override fun size() = closed.size.toLong()
    override fun all(): List<GroupInfo> = closed.values.toList()
    override fun allCommunityInfo() = emptyList<GroupInfo.CommunityGroupInfo>()
    override fun allLegacyGroupInfo() = emptyList<GroupInfo.LegacyGroupInfo>()
    override fun allClosedGroupInfo() = closed.values.toList()
    override fun createGroup() = newInfo("03" + "ff".repeat(32))
    override fun getOrConstructCommunityInfo(baseUrl: String, room: String, pubKeyHex: String) = throw NotImplementedError()
    override fun getOrConstructLegacyGroupInfo(accountId: String) = throw NotImplementedError()
    override fun getOrConstructClosedGroup(accountId: String) = closed[accountId] ?: newInfo(accountId)
    override fun set(groupInfo: GroupInfo) {
        if (groupInfo is GroupInfo.ClosedGroupInfo) { closed[groupInfo.groupAccountId] = groupInfo; dirtyFlag = true }
    }
    override fun erase(groupInfo: GroupInfo) {
        if (groupInfo is GroupInfo.ClosedGroupInfo) eraseClosedGroup(groupInfo.groupAccountId)
    }
    override fun eraseCommunity(baseCommunityInfo: BaseCommunityInfo) = false
    override fun eraseCommunity(server: String, room: String) = false
    override fun eraseLegacyGroup(accountId: String) = false
    override fun eraseClosedGroup(accountId: String) = (closed.remove(accountId) != null).also { if (it) dirtyFlag = true }

    override fun namespace() = 5
    override fun needsPush() = dirtyFlag
    override fun needsDump() = dirtyFlag
    override fun activeHashes() = listOf(label)
    override fun push(): ConfigPush { pushes++; return ConfigPush(emptyList<Bytes>(), 1, emptyList()) }
    override fun dump() = label.toByteArray()
    override fun encryptionDomain() = label
    override fun confirmPushed(seqNo: Long, hashes: Array<String>) { dirtyFlag = false }
    override fun dirty() = dirtyFlag
}
