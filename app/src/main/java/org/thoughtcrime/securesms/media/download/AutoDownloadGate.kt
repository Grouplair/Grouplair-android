package org.thoughtcrime.securesms.media.download

import android.app.Application
import android.net.ConnectivityManager
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

/** When automatic downloads may use mobile data. */
enum class NetworkMode(@param:androidx.annotation.StringRes val label: Int) {
    ALWAYS(network.loki.messenger.R.string.grouplair_download_always),
    GROUPS_ON_WIFI(network.loki.messenger.R.string.grouplair_download_groups_wifi),
    WIFI_ONLY(network.loki.messenger.R.string.grouplair_download_wifi),
}

/** Whether an automatic download may run right now: the user's network choice, and enough free space. */
@Singleton
class AutoDownloadGate @Inject constructor(
    private val application: Application,
    private val settings: AutoDownloadSettings,
) {
    // Attachments the user tapped themselves: those always download, on any network
    private val manual = Collections.synchronizedSet(mutableSetOf<Long>())

    fun markManual(attachmentRowId: Long) { manual += attachmentRowId }
    fun isManual(attachmentRowId: Long): Boolean = attachmentRowId in manual
    fun forget(attachmentRowId: Long) { manual -= attachmentRowId }

    fun isMetered(): Boolean =
        application.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false

    fun isLowOnSpace(): Boolean = application.filesDir.usableSpace.let { it in 1 until MIN_FREE_BYTES }

    fun isOpen(isGroup: Boolean): Boolean = isOpen(settings.networkMode, isGroup, isMetered(), isLowOnSpace())

    /** Why an automatic download waits, as text for the message; null when nothing holds it back. */
    fun waitingText(isGroup: Boolean): Int? = when {
        isLowOnSpace() -> network.loki.messenger.R.string.grouplair_waiting_space
        !isOpen(isGroup) -> network.loki.messenger.R.string.grouplair_waiting_wifi
        else -> null
    }

    companion object {
        const val MIN_FREE_BYTES = 1_000_000_000L

        fun isOpen(mode: NetworkMode, isGroup: Boolean, metered: Boolean, lowOnSpace: Boolean): Boolean = when {
            lowOnSpace -> false
            !metered -> true
            else -> mode == NetworkMode.ALWAYS || (mode == NetworkMode.GROUPS_ON_WIFI && !isGroup)
        }
    }
}
