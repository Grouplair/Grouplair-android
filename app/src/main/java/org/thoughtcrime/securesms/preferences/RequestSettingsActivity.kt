package org.thoughtcrime.securesms.preferences

import android.content.Intent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import dagger.hilt.android.AndroidEntryPoint
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.messagerequests.MessageRequestsActivity
import org.thoughtcrime.securesms.preferences.compose.ChatsPreferenceViewModel
import org.thoughtcrime.securesms.preferences.compose.PrivacySettingsPreferenceViewModel
import org.thoughtcrime.securesms.preferences.compose.RequestsPreferenceScreen

@AndroidEntryPoint
class RequestSettingsActivity : FullComposeScreenLockActivity() {

    @Composable
    override fun ComposeContent() {
        val viewModel: ChatsPreferenceViewModel by viewModels()
        val privacyViewModel: PrivacySettingsPreferenceViewModel by viewModels()

        RequestsPreferenceScreen(
            viewModel = viewModel,
            privacyViewModel = privacyViewModel,
            onViewRequests = { startActivity(Intent(this, MessageRequestsActivity::class.java)) },
            onBackPressed = this::finish,
        )
    }
}
