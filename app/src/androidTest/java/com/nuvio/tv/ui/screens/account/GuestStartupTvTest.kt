package com.nuvio.tv.ui.screens.account

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.printToString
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
            waitFor(hasText(context.getString(R.string.experience_mode_choose_title)))
            compose.onNode(hasText(context.getString(R.string.auth_qr_continue_without_account))).assertDoesNotExist()
            compose.onNode(hasClickAction() and hasText(context.getString(R.string.experience_mode_advanced)))
                .performSemanticsAction(SemanticsActions.OnClick)

            val home = hasContentDescription(context.getString(R.string.nav_home))
            val layout = button(context.getString(R.string.layout_selection_continue))
            waitFor(home or layout)
            val layoutActions = compose.onAllNodes(layout)
            val layoutCount = layoutActions.fetchSemanticsNodes().size
            if (layoutCount > 0) {
                layoutActions[layoutCount - 1].performSemanticsAction(SemanticsActions.OnClick)
            }
            waitFor(home)

            activity.recreate()
            waitFor(home)
        }
    }

    private fun button(label: String): SemanticsMatcher {
        val text = hasText(label)
        return hasClickAction() and (text or hasAnyDescendant(text))
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        try {
            compose.waitUntil(timeoutMillis = 45_000) {
                compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError(compose.onRoot(useUnmergedTree = true).printToString(6), failure)
        }
    }
}
