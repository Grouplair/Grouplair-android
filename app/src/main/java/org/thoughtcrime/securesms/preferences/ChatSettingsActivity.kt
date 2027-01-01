package org.thoughtcrime.securesms.preferences

import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import dagger.hilt.android.AndroidEntryPoint
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.preferences.compose.ChatsPreferenceScreen
import org.thoughtcrime.securesms.preferences.compose.ChatsPreferenceViewModel

@AndroidEntryPoint
class ChatSettingsActivity : FullComposeScreenLockActivity() {

    @Composable
    override fun ComposeContent() {
        val viewModel: ChatsPreferenceViewModel by viewModels()

        ChatsPreferenceScreen(viewModel = viewModel, onBackPressed = this::finish)
    }
}
