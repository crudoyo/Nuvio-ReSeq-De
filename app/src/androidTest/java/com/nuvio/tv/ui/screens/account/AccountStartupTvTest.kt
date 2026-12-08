package com.nuvio.tv.ui.screens.account

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.tv.MainActivity
import com.nuvio.tv.R
import com.nuvio.tv.data.local.ServerConfigurationStore
import com.nuvio.tv.domain.model.AuthState
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountStartupTvTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun freshInstallOffersNuvioQrAndLocalSetup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val server = ServerConfigurationStore(context).loadActive()
        assumeTrue(server.backendUrl == "https://api.nuvio.tv" && server.canSignIn)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            val qr = hasContentDescription(context.getString(R.string.cd_qr_login))
            compose.waitUntil(timeoutMillis = 45_000) {
                compose.onAllNodes(qr).fetchSemanticsNodes().isNotEmpty()
            }
            val guest = hasClickAction() and hasText(context.getString(R.string.auth_qr_continue_without_account))
            compose.onNode(guest).performSemanticsAction(SemanticsActions.OnClick)
            val setup = hasText(context.getString(R.string.experience_mode_choose_title))
            compose.waitUntil(timeoutMillis = 45_000) {
                compose.onAllNodes(setup).fetchSemanticsNodes().isNotEmpty()
            }
            activity.onActivity {
                assertEquals(AuthState.SignedOut, it.authManager.authState.value)
            }
        }
    }
}
