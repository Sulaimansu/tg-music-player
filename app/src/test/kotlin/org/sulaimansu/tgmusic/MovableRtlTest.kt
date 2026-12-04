package org.sulaimansu.tgmusic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Reproduces the user's report on v0.6.3 (Arabic phone, RTL): the Home widget
 * "sticks on the left and never drags to the left at all".
 * Drives the real Movable composable with injected touch swipes.
 */
@org.junit.FixMethodOrder(org.junit.runners.MethodSorters.NAME_ASCENDING)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MovableRtlTest {

    @get:Rule
    val rule = createComposeRule()

    private data class C(val x: Float, val y: Float, val w: Float, val h: Float)

    @OptIn(ExperimentalTestApi::class)
    private fun harness(
        dir: LayoutDirection,
        xIn: Float = 0.5f, yIn: Float = 0.3f, wIn: Float = 0.3f, hIn: Float = 0.1f,
        tag: String = "probe",
    ): () -> C? {
        var committed: C? = null
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                val d = LocalDensity.current
                val cw = with(d) { 400.dp.toPx() }
                val ch = with(d) { 800.dp.toPx() }
                Box(Modifier.size(400.dp, 800.dp)) {
                    Movable(xIn, yIn, wIn, hIn, cw, ch, true, true, {},
                        { x, y, w, h -> committed = C(x, y, w, h) }) {
                        Text(tag, Modifier.fillMaxSize())
                    }
                }
            }
        }
        return { committed }
    }

    private fun bounds(tag: String = "probe") = rule.onNodeWithText(tag).getBoundsInRoot()

    private fun dragLeft(px: Float = 150f, tag: String = "probe") =
        rule.onNodeWithText(tag).performTouchInput {
            swipe(center, center - Offset(px, 0f), durationMillis = 300)
        }

    private fun dragRight(px: Float = 150f, tag: String = "probe") =
        rule.onNodeWithText(tag).performTouchInput {
            swipe(center, center + Offset(px, 0f), durationMillis = 300)
        }

    // Robolectric loads native graphics libs on the first test of a JVM and can throw UnsatisfiedLinkError; absorb that here.
    @Test
    fun a_warmup() {
        try { harness(LayoutDirection.Ltr) } catch (_: Throwable) { }
    }

    @Test
    fun dragLeft_ltr_movesLeft() {
        harness(LayoutDirection.Ltr)
        val before = bounds()
        dragLeft()
        rule.waitForIdle()
        val after = bounds()
        assertTrue("LTR drag left: before=$before after=$after", after.left < before.left - 40.dp)
    }

    @Test
    fun dragLeft_rtl_movesLeft() {
        harness(LayoutDirection.Rtl)
        val before = bounds()
        dragLeft()
        rule.waitForIdle()
        val after = bounds()
        assertTrue("RTL drag left: before=$before after=$after", after.left < before.left - 40.dp)
    }

    @Test
    fun dragRight_rtl_movesRight() {
        harness(LayoutDirection.Rtl)
        val before = bounds()
        dragRight()
        rule.waitForIdle()
        val after = bounds()
        assertTrue("RTL drag right: before=$before after=$after", after.left > before.left + 40.dp)
    }

    @Test
    fun rtl_fromLeftEdge_dragRightThenLeft_roundTrips() {
        // user says the widget ends up stuck at the left edge: start there
        harness(LayoutDirection.Rtl, xIn = 0f)
        val start = bounds()
        dragRight()
        rule.waitForIdle()
        val moved = bounds()
        assertTrue("RTL drag right from left edge: start=$start moved=$moved", moved.left > start.left + 40.dp)
        dragLeft()
        rule.waitForIdle()
        val back = bounds()
        assertTrue("RTL drag back left: moved=$moved back=$back", back.left < moved.left - 40.dp)
    }

    // Absolute placement: left edge must equal x * containerWidth in BOTH directions.
    @Test
    fun placement_ltr_leftEqualsXTimesWidth() {
        harness(LayoutDirection.Ltr, xIn = 0.1f, wIn = 0.3f)
        val b = bounds()
        assertTrue("LTR left should be 40dp, was ${b.left}", kotlin.math.abs(b.left.value - 40f) < 1f)
    }

    @Test
    fun placement_rtl_leftEqualsXTimesWidth() {
        harness(LayoutDirection.Rtl, xIn = 0.1f, wIn = 0.3f)
        val b = bounds()
        assertTrue("RTL left should be 40dp, was ${b.left} (right edge ${b.right})", kotlin.math.abs(b.left.value - 40f) < 1f)
    }

    @Test
    fun rtl_dragFullyLeft_reachesLeftEdge() {
        harness(LayoutDirection.Rtl, xIn = 0.1f, wIn = 0.3f)
        dragLeft(300f)
        rule.waitForIdle()
        val b = bounds()
        assertTrue("RTL after big left drag, left should be ~0dp, was ${b.left}", b.left.value < 2f)
    }

    @Test
    fun rtl_dragFullyRight_staysOnScreen() {
        harness(LayoutDirection.Rtl, xIn = 0.1f, wIn = 0.3f)
        dragRight(600f)
        rule.waitForIdle()
        val b = bounds()
        assertTrue("RTL after big right drag, right edge must be <= 400dp, was ${b.right}", b.right.value <= 401f)
    }
}
