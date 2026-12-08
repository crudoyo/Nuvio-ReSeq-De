package com.nuvio.tv.ui.screens.account

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.tv.MainActivity
import com.nuvio.tv.R
import com.nuvio.tv.data.local.ServerConfigurationStore
import com.nuvio.tv.domain.model.AuthState
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GuestStartupTvTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun startupWithoutServerShowsLocalSetupInsteadOfSignIn() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeFalse(ServerConfigurationStore(context).loadActive().canSignIn)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            val setup = hasText(context.getString(R.string.experience_mode_choose_title))
            val account = hasText(context.getString(R.string.auth_qr_continue_without_account))
            compose.waitUntil(timeoutMillis = 45_000) {
                compose.onAllNodes(setup).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(account).assertDoesNotExist()
            activity.onActivity {
                assertEquals(AuthState.SignedOut, it.authManager.authState.value)
            }

            activity.recreate()
            compose.waitUntil(timeoutMillis = 45_000) {
                compose.onAllNodes(setup).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(account).assertDoesNotExist()
        }
    }
}
