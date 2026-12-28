package org.thoughtcrime.securesms.accounts

/** Keeps notifications of different accounts on this phone apart (thread/message ids repeat per database). */
object AccountNotifications {
    fun threadTag(threadId: Long, accountKey: String = CurrentProcess.accountKey): String = "thread-$accountKey-$threadId"

    fun messageTag(base: String, accountKey: String = CurrentProcess.accountKey): String = "$accountKey-$base"

    fun isOurs(tag: String?, accountKey: String = CurrentProcess.accountKey): Boolean =
        tag != null && (tag.startsWith("$accountKey-") || tag.startsWith("thread-$accountKey-"))
}
