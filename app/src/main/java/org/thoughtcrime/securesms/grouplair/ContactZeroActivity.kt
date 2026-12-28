package org.thoughtcrime.securesms.grouplair

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import network.loki.messenger.R
import org.session.libsession.utilities.Address
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.conversation.v2.ConversationActivityV2
import org.thoughtcrime.securesms.database.RecipientSettingsDatabase
import org.thoughtcrime.securesms.database.model.RecipientSettings
import org.thoughtcrime.securesms.preferences.compose.BasePreferenceScreens
import org.thoughtcrime.securesms.ui.components.FillButton
import org.thoughtcrime.securesms.ui.theme.LocalColors
import org.thoughtcrime.securesms.ui.theme.LocalDimensions
import org.thoughtcrime.securesms.ui.theme.LocalType
import javax.inject.Inject

/**
 * "Chat with Zero": opens a chat for people who want to reach Grouplair. The ID is never in the app; it is asked from
 * grouplair.com every time (the name "zero"), so it can change without an update.
 */
@AndroidEntryPoint
class ContactZeroActivity : FullComposeScreenLockActivity() {
    @Inject lateinit var names: GrouplairNames
    @Inject lateinit var recipients: RecipientSettingsDatabase

    @Composable
    override fun ComposeContent() {
        var attempt by remember { mutableIntStateOf(0) }
        var failed by remember { mutableStateOf(false) }
        LaunchedEffect(attempt) {
            failed = false
            val id = withTimeoutOrNull(TIMEOUT_MS) { names.resolve(NAME) }
            if (id == null) {
                failed = true
            } else {
                val address = Address.Standard(id)
                // Otherwise the chat shows an ID until the first answer; a real profile replaces this name
                withContext(Dispatchers.IO) { recipients.save(address) { withFallbackName(it) } }
                startActivity(ConversationActivityV2.createIntent(this@ContactZeroActivity, address))
                finish()
            }
        }

        BasePreferenceScreens(onBack = this::finish, title = stringResource(R.string.grouplair_contact_zero)) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(LocalDimensions.current.spacing),
                    verticalArrangement = Arrangement.spacedBy(LocalDimensions.current.spacing),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (failed) {
                        Text(stringResource(R.string.grouplair_contact_zero_failed), textAlign = TextAlign.Center,
                            style = LocalType.current.base, color = LocalColors.current.danger)
                        FillButton(stringResource(R.string.grouplair_try_again), Modifier.fillMaxWidth()) { attempt++ }
                    } else {
                        CircularProgressIndicator(color = LocalColors.current.accent)
                    }
                }
            }
        }
    }

    companion object {
        fun withFallbackName(r: RecipientSettings): RecipientSettings = if (r.name.isNullOrBlank()) r.copy(name = "Zero") else r

        private const val NAME = "zero"
        private const val TIMEOUT_MS = GrouplairNames.LOOKUP_TIMEOUT_MS
    }
}
