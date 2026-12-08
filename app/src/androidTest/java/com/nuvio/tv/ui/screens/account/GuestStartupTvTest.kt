package com.nuvio.tv.ui.screens.account

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nuvio.tv.MainActivity
import com.nuvio.tv.R
import com.nuvio.tv.data.local.ServerConfigurationStore
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GuestStartupTvTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun freshLocalProfileReachesHomeWithoutSignIn() {
        assumeFalse(ServerConfigurationStore(context).loadActive().canSignIn)
        ActivityScenario.launch(MainActivity::class.java).use { activity ->
            waitFor(R.string.experience_mode_choose_title)
            click(waitFor(R.string.experience_mode_advanced).second)

            val route = waitFor(R.string.layout_selection_continue, R.string.nav_home)
            if (route.first == R.string.layout_selection_continue) {
                click(route.second)
                waitFor(R.string.nav_home)
            }

            activity.recreate()
            waitFor(R.string.nav_home)
        }
    }

    private fun click(node: AccessibilityNodeInfo) {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return
            current = current.parent
        }
        throw AssertionError("Could not activate ${node.text}")
    }

    private fun waitFor(vararg labels: Int): Pair<Int, AccessibilityNodeInfo> {
        val deadline = SystemClock.elapsedRealtime() + 45_000
        val automation = instrumentation.uiAutomation
        val signInLabel = context.getString(R.string.auth_qr_continue_without_account)
        while (SystemClock.elapsedRealtime() < deadline) {
            val root = automation.rootInActiveWindow
            if (root != null) {
                assertTrue("Unexpected sign-in screen", root.findAccessibilityNodeInfosByText(signInLabel).isEmpty())
                for (id in labels) {
                    val label = context.getString(id)
                    val node = root.findAccessibilityNodeInfosByText(label).firstOrNull {
                        it.isVisibleToUser && (it.text?.toString() == label || it.contentDescription?.toString() == label)
                    }
                    if (node != null) return id to node
                }
            }
            SystemClock.sleep(250)
        }
        throw AssertionError("Expected to see ${labels.map { context.getString(it) }}")
    }
}
