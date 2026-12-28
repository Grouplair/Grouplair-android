package org.thoughtcrime.securesms.accounts

import java.io.File

/**
 * Grouplair multi-account folder layout.
 *
 * The active account lives in the app's normal folders under the data dir. Every inactive account lives in
 * `<dataDir>/accounts/<slot>/` with the same sub folders and runs in the process named after its slot.
 */
object AccountSlots {
    const val MAIN = "main"
    val SLOTS = listOf("s1", "s2", "s3", "s4")
    val MOVED_DIRS = listOf("databases", "shared_prefs", "files", "no_backup", "cache")

    /** The app's real data dir, also inside an account process (whose Context is redirected). */
    fun realDataDir(context: android.content.Context): File = File(context.applicationInfo.dataDir)

    fun sharedTokenFile(context: android.content.Context): File = File(accountsDir(realDataDir(context)), "fcm_token")

    fun accountsDir(dataDir: File): File = File(dataDir, "accounts")

    fun slotDir(dataDir: File, slot: String): File {
        require(slot in SLOTS) { "Unknown slot '$slot'" }
        return File(accountsDir(dataDir), slot)
    }

    /** Folders under the data dir that belong to the account (and move when switching). */
    fun isMovable(name: String): Boolean = name in MOVED_DIRS || name.startsWith("app_")

    /** Distinct JobScheduler id ranges, so WorkManager in different processes never overwrites each other's jobs. */
    fun jobIdRange(slot: String?): IntRange {
        val n = if (slot == null) 0 else SLOTS.indexOf(slot).also { require(it >= 0) { "Unknown slot '$slot'" } } + 1
        return (n * 100_000) until (n * 100_000 + 100_000)
    }
}
