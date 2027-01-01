package org.thoughtcrime.securesms.preferences

import android.content.Intent
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import dagger.hilt.android.AndroidEntryPoint
import org.thoughtcrime.securesms.FullComposeScreenLockActivity
import org.thoughtcrime.securesms.media.storage.StorageActivity
import org.thoughtcrime.securesms.preferences.compose.ChatsPreferenceViewModel
import org.thoughtcrime.securesms.preferences.compose.MediaStoragePreferenceScreen

@AndroidEntryPoint
class MediaStorageSettingsActivity : FullComposeScreenLockActivity() {

    @Composable
    override fun ComposeContent() {
        val viewModel: ChatsPreferenceViewModel by viewModels()

        MediaStoragePreferenceScreen(
            viewModel = viewModel,
            onStorageClicked = { startActivity(Intent(this, StorageActivity::class.java)) },
            onBackPressed = this::finish,
        )
    }
}
