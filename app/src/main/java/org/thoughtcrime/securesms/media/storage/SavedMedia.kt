package org.thoughtcrime.securesms.media.storage

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.session.libsession.messaging.sending_receiving.attachments.AttachmentId
import javax.inject.Inject
import javax.inject.Singleton

/** Media the user pressed "Save" on. Clearing media (by hand or by "Keep media") leaves these alone. */
@Singleton
class SavedMedia(private val load: () -> Set<String>, private val store: (Set<String>) -> Unit) {
    @Inject constructor(@ApplicationContext context: Context) : this(
        load = { prefs(context).getStringSet(KEY, emptySet()).orEmpty().toSet() },
        store = { prefs(context).edit().putStringSet(KEY, it).apply() },
    )

    @Synchronized fun add(id: AttachmentId) = store(load() + key(id))

    fun all(): Set<String> = load()

    companion object {
        private const val PREFS = "grouplair_saved_media"
        private const val KEY = "ids"

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        /** Row ids can be reused after a delete, the unique id can't. */
        fun key(id: AttachmentId): String = "${id.rowId}:${id.uniqueId}"
    }
}
