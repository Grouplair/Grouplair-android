package org.thoughtcrime.securesms.recoverypassword

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import network.loki.messenger.R
import org.thoughtcrime.securesms.ScreenLockActionBarActivity
import org.thoughtcrime.securesms.onboarding.OnBoardingPreferences.HAS_VIEWED_SEED
import org.thoughtcrime.securesms.preferences.PreferenceStorage
import org.thoughtcrime.securesms.ui.setComposeContent

@AndroidEntryPoint
class RecoveryPasswordActivity : ScreenLockActionBarActivity() {

    private val viewModel: RecoveryPasswordViewModel by viewModels()

    @Inject lateinit var prefsStorage: PreferenceStorage

    override fun onCreate(savedInstanceState: Bundle?, ready: Boolean) {
        super.onCreate(savedInstanceState, ready)
        supportActionBar!!.title = resources.getString(R.string.sessionRecoveryPassword)

        setComposeContent {
            val mnemonic by viewModel.mnemonic.collectAsState("")
            val seed by viewModel.seed.collectAsState(null)

            RecoveryPasswordScreen(
                mnemonic = mnemonic,
                seed = seed,
                copyMnemonic = viewModel::copyMnemonic
            )
        }

        // Set the seed as having been viewed when the user has seen this activity, which
        // removes the reminder banner on the HomeActivity.
        prefsStorage[HAS_VIEWED_SEED] = true
    }
}
