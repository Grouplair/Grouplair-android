package org.thoughtcrime.securesms.conversation.v2

/** Sucsession: may media be sent in a 1-on-1 chat? Session requires the other side to have accepted. */
object MediaSendRules {
    fun allowedFor1on1(approvedMe: Boolean, sendBeforeAccepted: Boolean): Boolean = approvedMe || sendBeforeAccepted
}
