package org.thoughtcrime.securesms.accounts

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** What the switcher shows about an account. Stored inside the account's own `files/`, so it moves with it. */
@Serializable
data class AccountMeta(
    val accountId: String? = null,
    val name: String? = null,
    val unread: Int = 0,
    val updatedAt: Long = 0,
) {
    companion object {
        const val FILE = "grouplair_account.json"
        const val AVATAR_FILE = "grouplair_account_avatar.png"

        private val json = Json { ignoreUnknownKeys = true }

        /** [accountDir] is the account's root (the data dir for the active one, `accounts/<slot>` otherwise). */
        fun read(accountDir: File): AccountMeta? =
            runCatching { json.decodeFromString(serializer(), File(accountDir, "files/$FILE").readText()) }.getOrNull()

        fun write(filesDir: File, meta: AccountMeta) {
            filesDir.mkdirs()
            val tmp = File(filesDir, "$FILE.tmp")
            tmp.writeText(json.encodeToString(serializer(), meta))
            tmp.renameTo(File(filesDir, FILE))
        }
    }
}
