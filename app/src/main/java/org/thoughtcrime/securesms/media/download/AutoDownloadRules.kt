package org.thoughtcrime.securesms.media.download

object AutoDownloadRules {
    /**
     * Whether attachments in a conversation are downloaded automatically, right when a message
     * arrives (also in the background, before the chat is opened).
     *
     * @param chatOverride explicit per-chat choice in conversation settings (null = follow defaults)
     * @param legacyOptIn the original Session per-chat flag, set when the user tapped "download" once
     * @param approved false for message requests from strangers: only automatic when [requestsOn]
     * @param requestsOn user allowed automatic download from message requests too
     */
    fun shouldAutoDownload(
        chatOverride: Boolean?,
        legacyOptIn: Boolean,
        globalOn: Boolean,
        groupsOn: Boolean,
        isGroupOrCommunity: Boolean,
        approved: Boolean,
        requestsOn: Boolean = false,
    ): Boolean {
        if (chatOverride != null) return chatOverride
        if (legacyOptIn) return true
        if (!globalOn) return false
        if (!approved && !requestsOn) return false
        return !isGroupOrCommunity || groupsOn
    }
}
