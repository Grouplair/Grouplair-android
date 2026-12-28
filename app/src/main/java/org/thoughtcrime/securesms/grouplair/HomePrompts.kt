package org.thoughtcrime.securesms.grouplair

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import network.loki.messenger.R
import org.thoughtcrime.securesms.database.AttachmentDatabase
import org.thoughtcrime.securesms.media.download.AutoDownloadGate
import org.thoughtcrime.securesms.media.download.AutoDownloadSettings
import org.thoughtcrime.securesms.media.download.NetworkMode
import org.thoughtcrime.securesms.ui.GetString
import org.thoughtcrime.securesms.ui.dialog.AlertDialog
import org.thoughtcrime.securesms.ui.dialog.DialogButtonData
import org.thoughtcrime.securesms.ui.RadioOption
import org.thoughtcrime.securesms.ui.components.DialogTitledRadioButton
import javax.inject.Inject
import javax.inject.Singleton

/** Questions on the home screen: a report after a crash, once which network media may use, and once the [ReportTour]. */
@Singleton
class HomePrompts @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: AutoDownloadSettings,
    private val gate: AutoDownloadGate,
    private val attachments: AttachmentDatabase,
) {
    enum class Prompt { CRASH, NETWORK }

    private val current = MutableStateFlow<Prompt?>(null)

    private val tour = ReportTour.get(context)

    suspend fun check() = withContext(Dispatchers.IO) {
        if (current.value != null || tour.step.value != null) return@withContext
        if (CrashMarker.take(context)) { current.value = Prompt.CRASH; return@withContext }
        if (askNetwork(settings.networkChosen, settings.globalEnabled && settings.groupsEnabled, gate.isMetered(), gate.isLowOnSpace()) &&
            attachments.getPendingDownloads(System.currentTimeMillis() - MAX_AGE_MS, 1).isNotEmpty()) current.value = Prompt.NETWORK
        if (current.value == null) tour.startOnce()
    }

    @Composable
    fun Content() {
        val prompt by current.collectAsState()
        val tourStep by tour.step.collectAsState()
        ReportTourPopups(tour, tourStep)
        when (prompt) {
            Prompt.CRASH -> {
                val activity = LocalContext.current
                AlertDialog(
                    onDismissRequest = { current.value = null },
                    title = stringResource(R.string.grouplair_crashed),
                    text = stringResource(R.string.grouplair_crashed_desc),
                    buttons = listOf(
                        DialogButtonData(text = GetString(R.string.grouplair_crashed_report)) {
                            activity.startActivity(ReportProblemActivity.intent(activity, crash = true))
                        },
                        DialogButtonData(text = GetString(R.string.grouplair_not_now)),
                    ),
                )
            }
            Prompt.NETWORK -> AlertDialog(
                // Closing it keeps the default; it is not asked again
                onDismissRequest = { choose(settings.networkMode) },
                title = stringResource(R.string.grouplair_ask_network),
                text = stringResource(R.string.grouplair_ask_network_desc),
                content = {
                    NetworkMode.entries.forEach { mode ->
                        DialogTitledRadioButton(option = RadioOption(value = mode, title = GetString(mode.label), selected = mode == settings.networkMode)) { choose(mode) }
                    }
                },
            )
            null -> Unit
        }
    }

    private fun choose(mode: NetworkMode) {
        settings.networkMode = mode   // also starts the waiting downloads when they are allowed now
        current.value = null
    }

    companion object {
        private const val MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000

        fun askNetwork(chosen: Boolean, groupsOn: Boolean, metered: Boolean, lowOnSpace: Boolean): Boolean =
            !chosen && groupsOn && metered && !lowOnSpace
    }
}
