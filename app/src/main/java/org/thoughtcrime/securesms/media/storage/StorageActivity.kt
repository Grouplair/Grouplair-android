package org.thoughtcrime.securesms.media.storage

import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import dagger.hilt.android.AndroidEntryPoint
import org.thoughtcrime.securesms.FullComposeScreenLockActivity

@AndroidEntryPoint
class StorageActivity : FullComposeScreenLockActivity() {
    private val viewModel: StorageViewModel by viewModels()

    @Composable
    override fun ComposeContent() {
        StorageScreen(viewModel = viewModel, onBack = this::finish)
    }
}
