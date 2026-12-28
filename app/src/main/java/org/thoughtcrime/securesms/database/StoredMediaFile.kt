package org.thoughtcrime.securesms.database

import java.io.File

/**
 * Finds a media file from the absolute path kept in the database. Switching accounts renames the folders the
 * path points into (see AccountSwitcher), so the file is looked up by name in this account's own folder.
 */
object StoredMediaFile {
    @JvmStatic
    fun resolve(partsDir: File, storedPath: String): File =
        File(partsDir, File(storedPath).name).takeIf { it.exists() } ?: File(storedPath)
}
