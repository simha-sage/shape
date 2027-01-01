package com.simhasage.shape

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class PhoneTest {
    private val app = ApplicationProvider.getApplicationContext<ShapeApp>()
    private val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
    private val notes = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val monday = LocalDate.of(2027, 1, 4)
    private val day = monday.toEpochDay()

    @Before fun allow() = shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

    private fun timerAlarm() = alarms.scheduledAlarms.firstOrNull { it.alarmClockInfo != null }

    @Test fun `app cannot go online and may set exact alarms`() {
        val asked = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!.toList()
        assertFalse(Manifest.permission.INTERNET in asked)
        assertTrue(Manifest.permission.USE_EXACT_ALARM in asked)
    }

    @Test fun `rest timer saves its end, sets an exact alarm and shows the time left`() = runBlocking {
        app.timers.startRest(day)
        val t = app.timers.running.value!!
        assertEquals(75_000, t.total)
        assertEquals(t, RunningTimer.fromJson(app.repo.dao.setting(Keys.TIMER)!!))
        assertEquals(t.endsAt, timerAlarm()!!.alarmClockInfo!!.triggerTime)
        val n = notes.allNotifications.single()
        assertEquals(t.endsAt, n.`when`); assertTrue(n.extras.getBoolean("android.chronometerCountDown"))
        app.timers.addSeconds(15)
        assertEquals(t.endsAt + 15_000, timerAlarm()!!.alarmClockInfo!!.triggerTime)
        app.timers.stop()
        assertNull(timerAlarm()); assertNull(app.repo.dao.setting(Keys.TIMER)); assertTrue(notes.allNotifications.isEmpty())
    }

    @Test fun `a timer survives when the phone closes the app`() = runBlocking {
        app.timers.startRest(day)
        val t = app.timers.running.value!!
        // A new process starts with empty memory and only the database.
        val again = Timers(app, app.repo, app.scope)
        assertNull(again.running.value)
        again.restore()
        assertEquals(t, again.running.value)
        again.stop(); app.timers.stop()
    }

    @Test fun `plank marks its set and starts the rest, and rings only once`() = runBlocking {
        app.repo.startSession(monday.plusDays(2))
        val d = day + 2
        app.timers.start(TimerKind.PLANK, 20, d, 0)
        val end = app.timers.running.value!!.endsAt
        app.timers.finish(end)
        val s = app.repo.dao.set(d, "plank", 0)!!
        assertTrue(s.done); assertEquals(20, s.seconds)
        val rest = app.timers.running.value!!
        assertEquals(TimerKind.REST, rest.kind)
        app.timers.finish(end) // the second call for the same timer changes nothing
        assertEquals(rest, app.timers.running.value)
        app.timers.stop()
    }

    @Test fun `a walk timer finishes the day`() = runBlocking {
        app.repo.startSession(monday.plusDays(1))
        app.timers.start(TimerKind.WALK, 35 * 60, day + 1)
        assertEquals(35 * 60_000L, app.timers.running.value!!.total)
        app.timers.finish(app.timers.running.value!!.endsAt)
        assertNotNull(app.repo.dao.session(day + 1)!!.finishedAt)
        assertEquals("Walk finished", notes.allNotifications.single().extras.getString("android.title"))
    }

    @Test fun `all sets done finishes the workout`() = runBlocking {
        app.repo.startSession(monday)
        val sets = Plan.day(monday, monday).moves.flatMap { p -> List(p.sets) { SetEntry(day, p.move.id, it, reps = 10) } }
        sets.dropLast(1).forEach { assertTrue(app.repo.finishSet(it)) }
        assertNull(app.repo.dao.session(day)!!.finishedAt)
        assertFalse(app.repo.finishSet(sets.last()))
        assertNotNull(app.repo.dao.session(day)!!.finishedAt)
    }

    @Test fun `today's line stays the same all day and there is none before the start`() = runBlocking {
        assertNull(app.repo.lineFor(monday.minusDays(1)))
        val line = app.repo.lineFor(monday)
        assertNotNull(line); assertEquals(line, app.repo.lineFor(monday))
    }

    @Test fun `backup and load bring everything back`() = runBlocking {
        app.repo.startSession(monday)
        app.repo.finishSet(SetEntry(day, "one_arm_dumbbell_row", 0, kg = 8.5, reps = 9))
        app.repo.finishSet(SetEntry(day, "band_pulldown", 0, band = "Medium", reps = 11))
        app.repo.tick(day, "chin_tuck", true); app.repo.saveBody(day + 6, 74.1, null)
        app.repo.set(Keys.REST, "90"); app.repo.set(Keys.ONBOARDED, "true"); app.repo.lineFor(monday)
        val before = app.repo.dao.everything()
        val file = app.repo.backup()
        app.repo.restore(Backup.Data(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))
        assertTrue(app.repo.dao.allSets().isEmpty())
        app.repo.restore(Backup.read(file))
        val after = app.repo.dao.everything()
        assertEquals(before.copy(settings = before.settings.sortedBy { it.name }), after.copy(settings = after.settings.sortedBy { it.name }))
    }

    @Test fun `a wrong file is refused`() {
        listOf("hello", "{}", """{"app":"other","version":1}""", """{"app":"shape","version":1}""").forEach {
            assertTrue(it, runCatching { Backup.read(it) }.isFailure)
        }
    }
}
