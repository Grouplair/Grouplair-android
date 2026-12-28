package org.thoughtcrime.securesms.grouplair

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.thoughtcrime.securesms.accounts.AccountSlots
import java.io.File

/**
 * Shows once where "Report a bug" is (2026-12-28): popup, tap your picture, tap the button, done. Once per phone, so the mark is
 * a file outside the account folders: a second account, or a new one after clearing data, doesn't get it again.
 * Stopped halfway means it starts again next time, [MAX_STARTS] times at most: it can't be skipped, so it must never be able to
 * lock someone out of the app.
 */
class ReportTour(private val seen: File) {
    enum class Step { INTRO, AVATAR, REPORT, DONE }

    private val _step = MutableStateFlow<Step?>(null)
    /** null = no tour running. */
    val step: StateFlow<Step?> get() = _step

    fun startOnce() {
        if (_step.value != null) return
        val starts = runCatching { seen.readText().trim() }.getOrNull().let { if (it == SEEN) return else it?.toIntOrNull() ?: 0 }
        if (starts >= MAX_STARTS || !write((starts + 1).toString())) return
        _step.value = Step.INTRO
    }

    /** The person did what [from] asks. Late or double taps for another step are ignored. */
    fun done(from: Step) {
        if (_step.value != from) return
        _step.value = when (from) {
            Step.INTRO -> Step.AVATAR
            Step.AVATAR -> Step.REPORT
            Step.REPORT -> {
                write(SEEN)
                Step.DONE
            }
            Step.DONE -> null
        }
    }

    private fun write(text: String): Boolean = runCatching { seen.parentFile?.mkdirs(); seen.writeText(text) }.isSuccess

    companion object {
        private const val SEEN = "seen"
        const val MAX_STARTS = 3
        @Volatile private var instance: ReportTour? = null

        fun get(context: Context): ReportTour = instance ?: synchronized(this) {
            instance ?: ReportTour(File(AccountSlots.accountsDir(AccountSlots.realDataDir(context)), "report_tour_seen")).also { instance = it }
        }
    }
}
