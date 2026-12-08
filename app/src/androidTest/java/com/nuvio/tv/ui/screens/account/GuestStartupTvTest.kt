package com.nuvio.tv.ui.screens.account

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.tv.MainActivity
import com.nuvio.tv.R
import com.nuvio.tv.data.local.ServerConfigurationStore
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GuestStartupTvTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun freshLocalProfileReachesHomeWithoutSignIn() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeFalse(ServerConfigurationStore(context).loadActive().canSignIn)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            val setup = hasText(context.getString(R.string.experience_mode_choose_title))
            compose.waitUntil(timeoutMillis = 30_000) {
                compose.onAllNodes(setup).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(hasText(context.getString(R.string.auth_qr_continue_without_account))).assertDoesNotExist()
            compose.onNode(hasText(context.getString(R.string.experience_mode_advanced)) and hasClickAction()).performClick()
            val confirmLayout = hasText(context.getString(R.string.layout_selection_continue)) and hasClickAction()
            compose.waitUntil(timeoutMillis = 30_000) {
                compose.onAllNodes(confirmLayout).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(confirmLayout).performClick()
            val home = hasContentDescription(context.getString(R.string.nav_home))
            compose.waitUntil(timeoutMillis = 45_000) {
                compose.onAllNodes(home).fetchSemanticsNodes().isNotEmpty()
            }
            activity.recreate()
            compose.waitUntil(timeoutMillis = 45_000) {
                compose.onAllNodes(home).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }
}
