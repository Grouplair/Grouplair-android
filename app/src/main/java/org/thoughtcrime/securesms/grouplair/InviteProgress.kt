package org.thoughtcrime.securesms.grouplair

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * How far the invites of each group are, for the header of the chat. Only on the phone that sends them, and only for
 * more people than go out at once: a few invites are gone before anybody could read it.
 */
@Singleton
class InviteProgress @Inject constructor() {
    sealed interface State
    data class Sending(val done: Int, val total: Int) : State
    data class Finished(val sent: Int, val failed: List<String>) : State

    private class Run(var jobs: Int = 0, var total: Int = 0, var done: Int = 0, val failed: LinkedHashSet<String> = LinkedHashSet(),
                      val retry: Boolean = false)

    private val runs = HashMap<String, Run>()
    private val _states = MutableStateFlow<Map<String, State>>(emptyMap())
    val states: StateFlow<Map<String, State>> get() = _states

    /** An invite job starts with [people] to do; a second job in the same group adds to the count. */
    @Synchronized fun begin(group: String, people: Int) {
        val run = runs.getOrPut(group) { Run() }
        if (run.retry && run.jobs == 0) run.total = 0 // retrying() already counted them
        run.jobs++
        run.total += people
        show(group, run)
    }

    /** [people] more are done: sent, or given up on. */
    @Synchronized fun advance(group: String, people: Int) {
        val run = runs[group] ?: return
        run.done += people
        show(group, run)
    }

    @Synchronized fun failed(group: String, ids: Collection<String>) { runs[group]?.failed?.addAll(ids) }

    /** A job is over. [complete] = false: stopped early (group gone), then there is nothing to report. */
    @Synchronized fun end(group: String, complete: Boolean) {
        val run = runs[group] ?: return
        if (--run.jobs > 0) return
        runs.remove(group)
        if (complete && visible(run)) set(group, Finished(run.done - run.failed.size, run.failed.toList())) else set(group, null)
    }

    /** "Try again" was tapped: count again from zero, also when only a few are left. */
    @Synchronized fun retrying(group: String, people: Int) {
        if (runs[group] != null) return
        runs[group] = Run(total = people, retry = true).also { show(group, it) }
    }

    /** The retry never got as far as sending. */
    @Synchronized fun retryFailed(group: String, ids: List<String>) {
        if (runs[group]?.jobs != 0) return
        runs.remove(group)
        set(group, Finished(0, ids))
    }

    @Synchronized fun dismiss(group: String) { if (runs[group] == null) set(group, null) }

    private fun visible(run: Run) = run.retry || run.total > InviteQueue.AT_ONCE
    private fun show(group: String, run: Run) = set(group, if (visible(run)) Sending(run.done, run.total) else null)
    private fun set(group: String, state: State?) = _states.update { if (state == null) it - group else it + (group to state) }
}
