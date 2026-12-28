package org.thoughtcrime.securesms.accounts

import java.io.File

data class AccountEntry(
    val slot: String,
    val meta: AccountMeta?,
    val avatar: File?,
    val active: Boolean,
) {
    val isSetUp: Boolean get() = meta?.accountId != null
}

/** Lists the accounts on this phone: the active one (main folders) first, then the slots in order. */
class AccountDirectory(private val dataDir: File) {

    private fun entry(slot: String, dir: File) = AccountEntry(
        slot = slot,
        meta = AccountMeta.read(dir),
        avatar = File(dir, "files/${AccountMeta.AVATAR_FILE}").takeIf { it.isFile },
        active = slot == AccountSlots.MAIN,
    )

    fun list(): List<AccountEntry> = buildList {
        add(entry(AccountSlots.MAIN, dataDir))
        for (slot in AccountSlots.SLOTS) {
            val dir = AccountSlots.slotDir(dataDir, slot)
            if (dir.isDirectory) add(entry(slot, dir))
        }
    }

    fun freeSlot(): String? = AccountSlots.SLOTS.firstOrNull { !AccountSlots.slotDir(dataDir, it).exists() }

    /**
     * "Add account" was cancelled before the new account was set up: the slot to go back to — the account we came
     * from ([returnTo]) or else the first set-up one. Null when the active account IS set up (nothing to cancel).
     */
    fun returnSlotForCancelledAdd(returnTo: String?): String? {
        val all = list()
        if (all.first().isSetUp) return null
        val others = all.filter { !it.active && it.isSetUp }
        return (others.firstOrNull { it.meta?.accountId == returnTo } ?: others.firstOrNull())?.slot
    }

    /** The slot ("main" for the active account) that holds [accountId], or null. */
    fun findSlot(accountId: String): String? = list().firstOrNull { it.meta?.accountId == accountId }?.slot
}
