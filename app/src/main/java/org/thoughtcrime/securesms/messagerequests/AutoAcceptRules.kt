package org.thoughtcrime.securesms.messagerequests

/** Sucsession: when a message request / group invite is accepted automatically, and the auto-reply. */
object AutoAcceptRules {
    enum class Kind { CONTACT, GROUP, BOT, OTHER }

    fun shouldAccept(kind: Kind, approved: Boolean, blocked: Boolean, contactsOn: Boolean, groupsOn: Boolean): Boolean {
        if (approved || blocked) return false
        return when (kind) {
            Kind.CONTACT -> contactsOn
            Kind.GROUP -> groupsOn
            // The Grouplair bot answers something the user did in a group (listing link, warning, approval): never hidden
            // under Message Requests, whatever the switches say (2026-12-25)
            Kind.BOT -> true
            Kind.OTHER -> false
        }
    }

    /** Text to send once after a contact request was auto-accepted; null = no auto-reply. */
    fun autoReplyText(kind: Kind, configured: String?): String? =
        configured?.trim()?.takeIf { kind == Kind.CONTACT && it.isNotEmpty() }
}
