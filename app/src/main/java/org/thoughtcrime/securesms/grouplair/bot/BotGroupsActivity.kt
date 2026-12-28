package org.thoughtcrime.securesms.grouplair.bot

import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import network.loki.messenger.R
import org.session.libsession.utilities.ConfigFactoryProtocol
import org.session.libsession.utilities.withUserConfigs
import org.session.libsignal.utilities.AccountId
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.CategoryCell
import org.thoughtcrime.securesms.ui.Divider
import org.thoughtcrime.securesms.ui.components.AccentFillButton
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import javax.inject.Inject

data class BotGroupRow(val id: String, val name: String, val members: Int, val active: Boolean, val botAdmin: Boolean, val role: String, val open: Int) {
    /** Groups we only reach as the owner of Grouplair: always signed with the account itself. */
    val asAccount: Boolean get() = role == "owner"

    companion object {
        fun parseAll(o: JsonObject) = o.list("groups").mapNotNull { it as? JsonObject }
            .map { BotGroupRow(it.text("id"), it.text("name"), it.int("members"), it.bool("active"), it.bool("botAdmin"), it.text("role"), it.int("open")) }

        /** One row per group; our own role in it wins from the owner's. What waits for someone comes first. */
        fun merge(rows: List<BotGroupRow>): List<BotGroupRow> = rows.groupBy { it.id }.values.map { same -> same.minBy { it.asAccount } }
            .sortedWith(compareByDescending<BotGroupRow> { it.open }.thenByDescending { it.active }.thenBy { it.name.lowercase() })
    }
}

/** All groups whose bot we may manage. Hidden ID groups are asked one by one, each as our identity there. */
class BotGroupsLoader @Inject constructor(private val client: BotAdminClient, private val configFactory: ConfigFactoryProtocol) {
    /** null = no answer. */
    suspend fun load(): List<BotGroupRow>? = coroutineScope {
        val hidden = configFactory.withUserConfigs { c -> c.userGroups.allClosedGroupInfo() }
            .filterNot { it.kicked || it.destroyed }.map { it.groupAccountId }.filter { configFactory.isGrouplairProtected(AccountId(it)) }
        val account = async { client.call("groups", null) }
        val others = hidden.map { g -> async { client.call("groups", g) } }.awaitAll()
        val first = account.await()
        if (first.status != BotStatus.OK) null else BotGroupRow.merge((others.filter { it.status == BotStatus.OK } + first).flatMap(BotGroupRow::parseAll))
    }
}

@HiltViewModel
class BotGroupsViewModel @Inject constructor(private val loader: BotGroupsLoader) : ViewModel() {
    data class UiState(val groups: List<BotGroupRow>? = null, val failed: Boolean = false)
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    fun load() {
        viewModelScope.launch {
            val rows = loader.load()
            _state.value = if (rows != null) UiState(rows) else _state.value.copy(failed = true)
        }
    }
}

/** Grouplair: every group with the bot that you manage, with what waits for you. */
@AndroidEntryPoint
class BotGroupsActivity : FullComposeScreenLockActivity() {
    private val viewModel: BotGroupsViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        viewModel.load()
    }

    @Composable
    override fun ComposeContent() {
        val state by viewModel.state.collectAsState()
        BasePreferenceScreens(onBack = this::finish, title = stringResource(R.string.grouplair_my_groups)) {
            val rows = state.groups
            when {
                rows == null && state.failed -> item {
                    Info(R.string.grouplair_bot_offline)
                    AccentFillButton(stringResource(R.string.retry), Modifier.fillMaxWidth(), onClick = viewModel::load)
                }
                rows == null -> item { CircularProgressIndicator(color = LocalColors.current.accent) }
                rows.isEmpty() -> item { Info(R.string.grouplair_my_groups_empty) }
                else -> {
                    section(R.string.grouplair_my_groups_yours, rows.filterNot { it.asAccount })
                    section(R.string.grouplair_my_groups_other, rows.filter { it.asAccount })
                }
            }
        }
    }

    private fun LazyListScope.section(@StringRes title: Int, rows: List<BotGroupRow>) {
        if (rows.isNotEmpty()) item {
            CategoryCell(Modifier.padding(bottom = LocalDimensions.current.smallSpacing), title = stringResource(title)) {
                Column {
                    rows.forEachIndexed { i, g ->
                        if (i > 0) Divider()
                        val state = when { !g.botAdmin -> R.string.grouplair_my_groups_no_admin; g.active -> R.string.grouplair_bot_on; else -> R.string.grouplair_bot_off }
                        BotRow(R.drawable.ic_users_round, g.name, pluralStringResource(R.plurals.grouplair_my_groups_members, g.members, g.members) + ", " + stringResource(state), count = g.open) {
                            startActivity(BotAdminActivity.intent(this@BotGroupsActivity, g.id, g.asAccount))
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Info(@StringRes text: Int) = Text(stringResource(text), Modifier.fillMaxWidth().padding(LocalDimensions.current.smallSpacing), style = LocalType.current.base, color = LocalColors.current.textSecondary)
}
