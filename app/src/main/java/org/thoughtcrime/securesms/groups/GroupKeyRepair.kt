package org.thoughtcrime.securesms.groups

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.ConfigUpdateNotification
import org.session.libsession.utilities.getGroup
import org.session.libsession.utilities.withGroupConfigs
import org.session.libsession.utilities.withMutableGroupConfigs
import org.session.libsignal.utilities.AccountId
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.auth.AuthAwareComponent
import org.thoughtcrime.securesms.auth.LoggedInState
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Two admins (or an admin and the Grouplair bot) who change a group at the same moment both make a new key. One wins, and
 * whoever was only in the other one is locked out: the group shows up with 0 members and no messages. libsession reports
 * it (needsRekey) but Session Android never acts on it; one new key for everybody lets them in (2026-12-25).
 */
@Singleton
class GroupKeyRepair @Inject constructor(
    private val configFactory: ConfigFactoryProtocol,
) : AuthAwareComponent {

    override suspend fun doWhileLoggedIn(loggedInState: LoggedInState) = coroutineScope {
        val repairer = Repairer(
            needsRekey = { id ->
                val group = AccountId(id)
                configFactory.getGroup(group)?.let { it.adminKey != null && !it.destroyed && !it.kicked } == true &&
                    configFactory.withGroupConfigs(group) { it.groupKeys.needsRekey() }
            },
            rekey = { id -> configFactory.withMutableGroupConfigs(AccountId(id)) { it.rekey() } },
        )
        configFactory.configUpdateNotifications
            .filterIsInstance<ConfigUpdateNotification.GroupConfigsUpdated>()
            .collect { repairer.check(this, it.groupId.hexString) }
    }

    class Repairer(
        private val needsRekey: (String) -> Boolean,
        private val rekey: (String) -> Unit,
        /** The bot repairs after 30 s; phones come later and not all at once, or they would clash again. */
        private val waitMs: () -> Long = { Random.nextLong(60_000, 180_000) },
    ) {
        private val waiting = HashSet<String>()

        fun check(scope: CoroutineScope, group: String) {
            if (!safely(false) { needsRekey(group) }) return
            synchronized(waiting) { if (!waiting.add(group)) return }
            scope.launch {
                try {
                    delay(waitMs())
                    if (safely(false) { needsRekey(group) }) {
                        safely(Unit) { rekey(group) }
                        Log.i("GroupKeyRepair", "Two admins changed the keys at once: made a new one")
                    }
                } finally {
                    synchronized(waiting) { waiting.remove(group) }
                }
            }
        }

        private fun <T> safely(fallback: T, block: () -> T): T = try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) {
            Log.w("GroupKeyRepair", "Could not check or repair a group key", e)
            fallback
        }
    }
}
