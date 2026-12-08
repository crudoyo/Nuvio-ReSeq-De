package com.nuvio.tv.mobile

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.tv.data.local.ServerConfigurationStore
import com.nuvio.tv.livetv.sports.OpenLigaDb
import com.nuvio.tv.livetv.sports.SportsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MobileDeStartupTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun localStartupOffersNuvioSignInAndThirdDivisionStandings() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageName == "io.github.crudoyo.nuvioreseq.de.mobile")
        assertTrue(ServerConfigurationStore(context).loadActive().canSignIn)
        ActivityScenario.launch(MobileActivity::class.java).use { activity ->
            // Mobile opens the main navigation without making a sign-in mandatory.
            tap("Settings")
            tap("Nuvio account")
            tap("Sign in to Nuvio")
            waitFor(hasClickAction() and hasText("Open Nuvio sign-in"))
            tap("Cancel sign-in")

            tap("Live TV")
            tap("Sports")
            val teams = hasContentDescription("Teams")
            val sportsToolbar = hasScrollAction() and hasAnyDescendant(hasText("My Sports"))
            waitFor(sportsToolbar)
            compose.onNode(sportsToolbar).performScrollToNode(teams)
            compose.onNode(teams).performClick()

            val competitionSearch = hasSetTextAction() and hasText("Find competition")
            waitFor(competitionSearch)
            compose.onNode(competitionSearch).performTextReplacement("3. Liga")
            tap("3. Liga")
            val picker = hasScrollAction() and hasAnyDescendant(competitionSearch)
            val pin = hasText("Pin to Sports Hub") and hasClickAction()
            compose.onNode(picker).performScrollToNode(pin)
            compose.onNode(pin).performSemanticsAction(SemanticsActions.OnClick)

            lateinit var sports: SportsRepository
            activity.onActivity { sports = it.sports.get() }
            compose.waitUntil(timeoutMillis = 15_000) {
                OpenLigaDb.LEAGUE_ID in sports.follows.value.pins
            }
            assertTrue(sports.tableLeagues().any { it.id == OpenLigaDb.LEAGUE_ID })
            val table = runBlocking { sports.standings(OpenLigaDb.LEAGUE_ID) }
            assertEquals("OpenLigaDB", table?.source)
            assertTrue(table?.groups?.any { it.rows.isNotEmpty() } == true)
        }
    }

    private fun tap(text: String) {
        val action = hasText(text) and hasClickAction() and !hasSetTextAction()
        waitFor(action)
        compose.onNode(action).performClick()
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        try {
            compose.waitUntil(timeoutMillis = 45_000) {
                compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("Expected to find ${matcher.description}", failure)
        }
    }
}
