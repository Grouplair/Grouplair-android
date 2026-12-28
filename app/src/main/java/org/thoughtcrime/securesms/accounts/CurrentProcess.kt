package org.thoughtcrime.securesms.accounts

import android.app.Application
import android.os.Build
import java.io.File

/** Which Grouplair account process we are running in. */
object CurrentProcess {
    const val SWITCHER = "switch"

    /** The part after ':' in the process name, or null for the main process. */
    val suffix: String? by lazy { processName()?.substringAfter(':', "")?.takeIf { it.isNotEmpty() } }

    /** Null in the main process (active account), else "s1".."s4". */
    val slot: String? get() = suffix?.takeIf { it in AccountSlots.SLOTS }

    val isSwitcher: Boolean get() = suffix == SWITCHER

    /** Short id of the account this process holds, used to keep notification tags apart. Set once logged in. */
    @Volatile
    var accountKey: String = ""

    private fun processName(): String? =
        if (Build.VERSION.SDK_INT >= 28) Application.getProcessName()
        else runCatching { File("/proc/self/cmdline").readText().trim('\u0000', ' ', '\n') }.getOrNull()
}
