package org.thoughtcrime.securesms.accounts

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream

/**
 * Redirects all private storage of an inactive account's process into `<dataDir>/accounts/<slot>/`, with the
 * same sub folder names Android uses, so the folder can later become the main folders by renaming.
 */
class SlotContext(base: Context, private val slotDir: File) : ContextWrapper(base) {

    private fun dir(name: String): File = File(slotDir, name).apply { mkdirs() }

    override fun getDataDir(): File = slotDir.apply { mkdirs() }
    override fun getFilesDir(): File = dir("files")
    override fun getCacheDir(): File = dir("cache")
    override fun getCodeCacheDir(): File = baseContext.codeCacheDir
    override fun getNoBackupFilesDir(): File = dir("no_backup")
    override fun getDir(name: String, mode: Int): File = dir("app_$name")

    override fun getDatabasePath(name: String): File =
        if (name.startsWith(File.separator)) File(name) else File(dir("databases"), name)

    override fun deleteDatabase(name: String): Boolean {
        val db = getDatabasePath(name)
        var deleted = db.delete()
        for (suffix in listOf("-journal", "-shm", "-wal")) {
            deleted = File(db.path + suffix).delete() || deleted
        }
        return deleted
    }

    override fun databaseList(): Array<String> = dir("databases").list()?.map { it }?.toTypedArray() ?: emptyArray()

    private fun prefsFile(name: String) = File(dir("shared_prefs"), "$name.xml")

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        getSharedPreferencesByFile.invoke(baseContext, prefsFile(name), mode) as SharedPreferences

    override fun deleteSharedPreferences(name: String): Boolean {
        val file = prefsFile(name)
        File(file.path + ".bak").delete()
        return !file.exists() || file.delete()
    }

    @Throws(FileNotFoundException::class)
    override fun openFileInput(name: String): FileInputStream = FileInputStream(File(filesDir, name))

    @Throws(FileNotFoundException::class)
    override fun openFileOutput(name: String, mode: Int): FileOutputStream =
        FileOutputStream(File(filesDir, name), mode and Context.MODE_APPEND != 0)

    override fun deleteFile(name: String): Boolean = File(filesDir, name).delete()
    override fun fileList(): Array<String> = filesDir.list()?.map { it }?.toTypedArray() ?: emptyArray()
    override fun getFileStreamPath(name: String): File = File(filesDir, name)

    companion object {
        /** `Context.getSharedPreferences(File, int)`: an @removed (still callable) platform API, not in the SDK stubs. */
        private val getSharedPreferencesByFile by lazy {
            Context::class.java.getMethod("getSharedPreferences", File::class.java, Int::class.javaPrimitiveType)
        }

        /** Wraps [base] when [slot] names an inactive account's process; returns [base] for the main process. */
        fun wrap(base: Context, slot: String? = CurrentProcess.slot): Context =
            if (slot == null) base else SlotContext(base, AccountSlots.slotDir(base.dataDir, slot))
    }
}
