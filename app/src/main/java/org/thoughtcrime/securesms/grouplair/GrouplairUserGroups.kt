package org.thoughtcrime.securesms.grouplair

import network.loki.messenger.libsession_util.MutableUserGroupsConfig
import network.loki.messenger.libsession_util.util.GroupInfo

/**
 * The user's groups as the app sees them: protected Grouplair groups live in [vault] (our own encrypted list in the
 * vault swarm, invisible to the official app), everything else in [main] (the standard UserGroups config).
 * Push/dump/merge members go to [main] only; the vault has its own push path (ConfigFactory/ConfigUploader).
 */
class GrouplairUserGroups(
    val main: MutableUserGroupsConfig,
    val vault: MutableUserGroupsConfig,
    /** Marked protected before any config exists for it (GrouplairProtectedGroups). */
    private val isPendingProtected: (String) -> Boolean,
) : MutableUserGroupsConfig by main {

    fun isProtected(groupIdHex: String): Boolean = vault.getClosedGroup(groupIdHex) != null || isPendingProtected(groupIdHex)

    private fun target(groupIdHex: String) = if (isProtected(groupIdHex)) vault else main

    override fun getClosedGroup(accountId: String) = target(accountId).getClosedGroup(accountId)
    override fun getOrConstructClosedGroup(accountId: String) = target(accountId).getOrConstructClosedGroup(accountId)
    override fun eraseClosedGroup(accountId: String) = target(accountId).eraseClosedGroup(accountId)

    override fun set(groupInfo: GroupInfo) =
        if (groupInfo is GroupInfo.ClosedGroupInfo) target(groupInfo.groupAccountId).set(groupInfo) else main.set(groupInfo)

    override fun erase(groupInfo: GroupInfo) =
        if (groupInfo is GroupInfo.ClosedGroupInfo) target(groupInfo.groupAccountId).erase(groupInfo) else main.erase(groupInfo)

    override fun allClosedGroupInfo(): List<GroupInfo.ClosedGroupInfo> =
        main.allClosedGroupInfo().filterNot { isProtected(it.groupAccountId) } + vault.allClosedGroupInfo()

    override fun sizeClosedGroup(): Long = allClosedGroupInfo().size.toLong()

    override fun all(): List<GroupInfo> =
        main.all().filterNot { it is GroupInfo.ClosedGroupInfo && isProtected(it.groupAccountId) } + vault.allClosedGroupInfo()

    override fun size(): Long = all().size.toLong()

    /**
     * Part 1 stored protected groups in [main]: move them into [vault] (an existing vault copy wins) and erase them
     * from [main], so the erase is pushed and the official app drops them. Returns whether anything moved.
     */
    fun migrateFromMain(): Boolean {
        val stale = main.allClosedGroupInfo().filter { isProtected(it.groupAccountId) }
        for (info in stale) {
            if (vault.getClosedGroup(info.groupAccountId) == null) vault.set(info)
            main.eraseClosedGroup(info.groupAccountId)
        }
        return stale.isNotEmpty()
    }
}
