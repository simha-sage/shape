package com.simhasage.shape

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.simhasage.shape.ui.Night
import com.simhasage.shape.ui.Onboarding
import com.simhasage.shape.ui.ProgressScreen
import com.simhasage.shape.ui.SessionScreen
import com.simhasage.shape.ui.SettingsScreen
import com.simhasage.shape.ui.ShapeTheme
import com.simhasage.shape.ui.TodayScreen
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    @get:Rule val rule = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<ShapeApp>()
    private val prefs = Prefs(onboarded = true)

    private fun show(content: @Composable () -> Unit) = rule.setContent { ShapeTheme { Box(Modifier.fillMaxSize().background(Night)) { content() } } }
    private fun shot(name: String) { rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/$name.png") }
    private fun waitFor(text: String) = rule.waitUntil(8_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    private fun tap(text: String) { waitFor(text); rule.onAllNodesWithText(text).onFirst().performClick() }
    private fun today(y: Int, m: Int, d: Int) = show { TodayScreen(app, prefs, LocalDate.of(y, m, d)) { _, _ -> } }

    @Test fun `before the start`() {
        today(2027, 1, 1); waitFor("Starts on Monday, 4 January")
        rule.onNodeWithText("Start").assertDoesNotExist(); rule.onNodeWithText("Look at this day").assertIsDisplayed()
        shot("01_before_start")
    }
    @Test fun `4 January`() {
        today(2027, 1, 4); waitFor("Start"); waitFor("Week 1 · Learn"); waitFor("2 × 8–12 each side"); shot("02_4_jan")
    }
    @Test fun `10 January`() { today(2027, 1, 10); waitFor("30 minutes"); waitFor("Weight and waist"); shot("03_10_jan") }
    @Test fun `10 February`() { today(2027, 2, 10); waitFor("Week 6 · Build"); waitFor("3 × 12–15"); shot("04_10_feb") }
    @Test fun `7 April`() {
        today(2027, 4, 7); waitFor("Week 14 · Push"); waitFor("3 × 6–10, heavier")
        assertEquals(3, rule.onAllNodesWithText("3 × 6–10, heavier").fetchSemanticsNodes().size); shot("05_7_apr")
    }

    @Test fun `arrows show other days`() {
        today(2027, 1, 4); waitFor("Start"); rule.onNodeWithContentDescription("Next day").performClick()
        waitFor("Tuesday, 5 January"); waitFor("35 minutes"); rule.onNodeWithText("Look at this day").assertIsDisplayed()
    }

    @Test fun `a whole workout, closed in the middle`() {
        val date = LocalDate.of(2027, 1, 4); val day = date.toEpochDay()
        runBlocking { app.repo.startSession(date) }
        var visit by mutableStateOf(0)
        show { key(visit) { if (visit != 1) SessionScreen(app, prefs, date, false) {} } }
        waitFor("Start 10 holds"); shot("10_chin_tuck")
        tap("Start 10 holds"); waitFor("Hold 1 of 10"); shot("11_chin_timer"); tap("Stop")
        repeat(4) { tap("Tick as done"); rule.mainClock.advanceTimeBy(600) }
        waitFor("Set 1 done"); shot("12_row")
        rule.onAllNodesWithText("Show wrong").onFirst().performClick(); rule.mainClock.advanceTimeBy(600); shot("13_row_wrong")
        rule.onNodeWithContentDescription("More weight").performClick(); rule.onNodeWithContentDescription("More reps").performClick()
        tap("Set 1 done"); waitFor("+15 s"); shot("14_rest")
        rule.waitUntil(5_000) { runBlocking { app.repo.dao.set(day, "one_arm_dumbbell_row", 0)?.done == true } }

        // Close the app in the middle, and open it again.
        visit = 1; rule.waitForIdle(); runBlocking { app.timers.stop() }; visit = 2
        waitFor("8.5 kg × 9"); waitFor("Set 2 done"); shot("15_opened_again")

        // The rest of the workout. Set 2 starts with the new weight.
        runBlocking { assertEquals(1, app.repo.dao.doneSetsOn(day).size) }
        Plan.day(date, date).moves.forEachIndexed { m, p ->
            for (i in (if (m == 0) 1 else 0) until p.sets) {
                tap("Set ${i + 1} done")
                rule.waitUntil(8_000) { runBlocking { app.repo.dao.set(day, p.move.id, i)?.done == true } }
                if (app.timers.running.value != null || !(m == 5 && i == 1)) { waitFor("+15 s"); runBlocking { app.timers.stop() } }
            }
            tap("Next: " + (Plan.workoutA.getOrNull(m + 1)?.name ?: "Summary")); rule.mainClock.advanceTimeBy(600)
        }
        waitFor("Well done"); waitFor("12 of 12"); shot("16_summary")
        assertEquals(8.5, runBlocking { app.repo.dao.set(day, "one_arm_dumbbell_row", 1)!!.kg!! }, 0.0)
    }

    @Test fun `push phase has an optional 4th set`() {
        val date = LocalDate.of(2027, 4, 7)
        runBlocking {
            app.repo.startSession(date)
            Plan.posture.forEach { app.repo.tick(date.toEpochDay(), it.id, true) }
            repeat(3) { app.repo.finishSet(SetEntry(date.minusDays(4).toEpochDay(), "goblet_squat", it, kg = 12.0, reps = 10)) }
        }
        show { SessionScreen(app, prefs, date, false) {} }
        waitFor("Set 4 (optional)"); waitFor("Last time every set reached 10. Use a little more weight."); shot("20_push_squat")
    }

    @Test fun plank() {
        val date = LocalDate.of(2027, 2, 10); val day = date.toEpochDay()
        runBlocking {
            app.repo.startSession(date); Plan.posture.forEach { app.repo.tick(day, it.id, true) }
            Plan.day(Plan.DEFAULT_START, date).moves.take(3).forEach { p -> repeat(p.sets) { app.repo.finishSet(SetEntry(day, p.move.id, it, reps = 12)) } }
        }
        show { SessionScreen(app, prefs, date, false) {} }
        waitFor("Start 20 seconds"); shot("21_plank"); tap("Start 20 seconds"); waitFor("Stop here"); shot("22_plank_timer")
        runBlocking { app.timers.finish(app.timers.running.value!!.endsAt) }
        waitFor("+15 s"); runBlocking { app.timers.stop() }; waitFor("Set 2 done")
    }

    @Test fun `sunday saves weight and waist`() {
        val date = LocalDate.of(2027, 1, 10)
        runBlocking { app.repo.startSession(date) }
        show { SessionScreen(app, prefs, date, false) {} }
        waitFor("Start 30 minutes"); shot("23_walk"); tap("Walk done"); tap("Next: Weight and waist")
        waitFor("Weight in kg"); rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Weight in kg").performTextInput("74.1"); rule.onNodeWithText("Waist in cm").performTextInput("88,5"); shot("24_body")
        tap("Save"); waitFor("Well done")
        rule.waitUntil(5_000) { runBlocking { app.repo.dao.allBodyChecks() } == listOf(BodyCheck(date.toEpochDay(), 74.1, 88.5)) }
    }

    @Test fun progress() {
        runBlocking {
            val start = Plan.DEFAULT_START
            for (w in 0 until 15L) {
                val sun = start.plusDays(w * 7 + 6).toEpochDay()
                app.repo.saveBody(sun, 74.4 - w * .25 + (w % 3) * .15, 90 - w * .3)
                listOf(0L, 2L, 4L, 5L).forEach { d ->
                    val date = start.plusDays(w * 7 + d)
                    app.repo.startSession(date)
                    app.repo.finishSet(SetEntry(date.toEpochDay(), if (d == 0L || d == 4L) "one_arm_dumbbell_row" else "plank", 0, kg = if (d == 0L || d == 4L) 8 + (w / 2) * .5 else null, reps = 8 + (w % 4).toInt(), seconds = 20))
                    app.repo.finishWorkout(date.toEpochDay())
                }
            }
        }
        show { ProgressScreen(app, prefs, LocalDate.of(2027, 4, 16)) }
        waitFor("4 of 4 workouts"); rule.mainClock.advanceTimeBy(2000); shot("30_progress")
        rule.onNodeWithText("Waist").performScrollTo(); rule.mainClock.advanceTimeBy(1500); shot("31_weight")
        rule.onNodeWithText("Best for each move").performScrollTo(); rule.mainClock.advanceTimeBy(1500); shot("32_moves")
    }

    @Test fun `empty progress`() { show { ProgressScreen(app, prefs, LocalDate.of(2027, 1, 4)) }; waitFor("In weeks 1–4, 3 is a full week."); shot("33_progress_empty") }
    @Test fun settings() { show { SettingsScreen(app, prefs) }; waitFor("Save backup"); shot("40_settings") }
    @Test fun `first start shows the Safety box`() {
        var finished = false
        show { Onboarding { finished = true } }
        Plan.safety.forEach { rule.onNodeWithText(it).assertExists() }; shot("41_safety")
        tap("I have read this"); waitFor("Open Autostart"); rule.mainClock.advanceTimeBy(800); shot("42_phone"); tap("Finish"); assertTrue(finished)
    }
}
