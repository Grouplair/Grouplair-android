package org.thoughtcrime.securesms.accounts

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Swaps the active account's folders with an inactive slot's folders using renames on one filesystem.
 *
 * Phases, each recorded in `accounts/switch.journal` before it starts:
 *  1. main folders → `accounts/.tmp`
 *  2. `accounts/<slot>` folders → main
 *  3. `accounts/.tmp` folders → `accounts/<slot>`
 * Every phase is idempotent (it only moves what is still in its source), so [recover] simply redoes the
 * recorded phase and the ones after it. Must only run while no process uses either account.
 * The records are written before anything moves: later on only a rename is needed, also when the phone is full.
 */
class AccountSwitcher(private val dataDir: File) {

    private val accountsDir = AccountSlots.accountsDir(dataDir)
    private val journal = File(accountsDir, "switch.journal")
    private val tmpDir = File(accountsDir, ".tmp")

    fun journalExists(): Boolean = journal.exists()

    private val lock = File(accountsDir, "switch.lock")

    /** Held by the switcher from before it kills the account processes until the folders are swapped. */
    fun acquireLock() {
        accountsDir.mkdirs()
        lock.writeText(System.currentTimeMillis().toString())
    }

    fun releaseLock() {
        lock.delete()
    }

    /** True while a live switcher holds the lock; a lock older than [staleMs] is left by a dead switcher. */
    fun isLocked(now: Long = System.currentTimeMillis(), staleMs: Long = LOCK_STALE_MS): Boolean =
        lock.exists() && now - lock.lastModified() < staleMs

    fun switchTo(slot: String) = switchTo(slot, crashAfterPhase = 0, crashHalfway = false)

    /** [crashAfterPhase]/[crashHalfway] are for tests: stop (without finishing) in that phase. */
    internal fun switchTo(slot: String, crashAfterPhase: Int, crashHalfway: Boolean) {
        val slotDir = AccountSlots.slotDir(dataDir, slot)
        require(slotDir.isDirectory) { "Slot '$slot' does not exist" }
        check(!journalExists()) { "A switch is already in progress" }
        for (phase in 1..3) prepareJournal(slot, phase)
        run(slot, fromPhase = 1, crashAfterPhase = crashAfterPhase, crashHalfway = crashHalfway)
    }

    /** Finishes an interrupted switch. Returns true if there was one. */
    fun recover(): Boolean {
        if (!journalExists()) return false
        val lines = journal.readLines()
        val slot = lines.getOrNull(0)?.trim().orEmpty()
        val phase = lines.getOrNull(1)?.trim()?.toIntOrNull() ?: 1
        require(slot in AccountSlots.SLOTS) { "Corrupt switch journal" }
        run(slot, fromPhase = phase, crashAfterPhase = 0, crashHalfway = false)
        return true
    }

    private fun run(slot: String, fromPhase: Int, crashAfterPhase: Int, crashHalfway: Boolean) {
        val slotDir = AccountSlots.slotDir(dataDir, slot)
        for (phase in fromPhase..3) {
            if (phase != fromPhase || !journalExists()) writeJournal(slot, phase)
            val (from, to) = when (phase) {
                1 -> dataDir to tmpDir
                2 -> slotDir to dataDir
                else -> tmpDir to slotDir
            }
            to.mkdirs()
            moveAccountDirs(from, to, stopHalfway = crashHalfway && phase == crashAfterPhase)
            if (phase == crashAfterPhase) return
        }
        tmpDir.delete()
        journal.delete()
    }

    private fun moveAccountDirs(from: File, to: File, stopHalfway: Boolean) {
        val dirs = from.listFiles { f -> f.isDirectory && AccountSlots.isMovable(f.name) }.orEmpty().sortedBy { it.name }
        val limit = if (stopHalfway) dirs.size / 2 else dirs.size
        for (dir in dirs.take(limit)) {
            val target = File(to, dir.name)
            if (target.exists()) {
                // An empty target (e.g. created by a process that started too early) can be replaced.
                if (target.isDirectory && target.list().isNullOrEmpty()) target.delete()
                // Moved before the interruption; Android makes a new, empty cache folder whenever the app starts.
                else if (dir.list().isNullOrEmpty()) { dir.delete(); continue }
                else throw FileAlreadyExistsException(dir, target, "Cannot move ${dir.name}: target already exists")
            }
            if (!dir.renameTo(target)) throw IOException("Failed to move ${dir.path} to ${target.path}")
        }
    }

    private fun prepared(phase: Int) = File(accountsDir, "switch.journal.$phase")

    private fun prepareJournal(slot: String, phase: Int) {
        accountsDir.mkdirs()
        FileOutputStream(prepared(phase)).use { out ->
            out.write("$slot\n$phase\n".toByteArray())
            out.fd.sync()
        }
    }

    private fun writeJournal(slot: String, phase: Int) {
        // Not there when an older version started this switch
        if (!prepared(phase).exists()) prepareJournal(slot, phase)
        if (!prepared(phase).renameTo(journal)) throw IOException("Failed to write switch journal")
    }

    companion object {
        const val LOCK_STALE_MS = 15_000L
    }

    /** Creates the folder of the first free slot and returns its name, or null when all slots are used. */
    fun createEmptySlot(): String? {
        val slot = AccountSlots.SLOTS.firstOrNull { !AccountSlots.slotDir(dataDir, it).exists() } ?: return null
        if (!AccountSlots.slotDir(dataDir, slot).mkdirs()) throw IOException("Failed to create slot $slot")
        return slot
    }

    /** Deletes an inactive account's folder. Callers must have stopped its process and asked the user first. */
    fun removeSlot(slot: String) {
        require(slot in AccountSlots.SLOTS) { "Refusing to remove '$slot'" }
        AccountSlots.slotDir(dataDir, slot).deleteRecursively()
    }
}
