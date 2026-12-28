package org.thoughtcrime.securesms.groups

import org.session.libsession.snode.model.RetrieveMessageResponse

/**
 * All key messages of a group, not just the first helping (2026-12-25, session-android issue 2294).
 *
 * A storage node returns about 1.5 MB at a time, oldest first. Every change of members adds a key as big as the group, so a
 * big or long-running group holds more than that. Somebody new then only got old keys, none of them theirs: the group
 * opened with 0 members and no messages, and what could not be opened yet was marked as received.
 */
object GroupKeyPages {
    /** Below this a node cannot have held anything back, so there is no need to ask again. */
    const val FULL_PAGE_BYTES = 1_000_000
    private const val MAX_PAGES = 40

    suspend fun rest(
        first: List<RetrieveMessageResponse.Message>,
        next: suspend (lastHash: String) -> List<RetrieveMessageResponse.Message>,
    ): List<RetrieveMessageResponse.Message> {
        val all = first.toMutableList()
        var page = first
        var pages = 1
        while (page.sumOf { it.dataB64?.length ?: 0 } >= FULL_PAGE_BYTES && pages++ < MAX_PAGES) {
            page = next(page.last().hash)
            all += page
        }
        return all
    }
}
