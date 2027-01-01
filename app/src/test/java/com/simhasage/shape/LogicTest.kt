package com.simhasage.shape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class LogicTest {
    private val start = Plan.DEFAULT_START
    private fun day(y: Int, m: Int, d: Int) = Plan.day(start, LocalDate.of(y, m, d))

    @Test fun `4 January 2027 is week 1 with posture and Workout A with 2 sets`() {
        val p = day(2027, 1, 4)
        assertEquals(1, p.week); assertEquals(Phase.LEARN, p.phase); assertEquals(DayKind.A, p.kind)
        assertEquals(4, p.posture.size); assertEquals(6, p.moves.size)
        assertTrue(p.moves.all { it.sets == 2 && it.optionalSets == 0 })
        assertEquals(50, p.totalMinutes)
    }

    @Test fun `10 January 2027 is a 30 minute easy walk, then weight and waist`() {
        val p = day(2027, 1, 10)
        assertEquals(DayKind.SUNDAY, p.kind); assertEquals(30, p.walkMinutes); assertTrue(p.bodyCheck)
        assertTrue(p.posture.isEmpty() && p.moves.isEmpty())
    }

    @Test fun `10 February 2027 is week 6 with full Workout B`() {
        val p = day(2027, 2, 10)
        assertEquals(6, p.week); assertEquals(Phase.BUILD, p.phase); assertEquals(DayKind.B, p.kind); assertEquals(4, p.posture.size)
        assertEquals(listOf("3 × 8–12", "3 × 8–12", "3 × 12–15", "3 × 20–40 seconds", "3 × 8 each side"), p.moves.map { it.target })
    }

    @Test fun `7 April 2027 is week 14, Workout B, first 3 moves at 6 to 10`() {
        val p = day(2027, 4, 7)
        assertEquals(14, p.week); assertEquals(Phase.PUSH, p.phase); assertEquals(DayKind.B, p.kind)
        assertTrue(p.moves.take(3).all { it.min == 6 && it.max == 10 && it.sets == 3 && it.optionalSets == 1 })
        assertEquals(listOf("3 × 20–40 seconds", "3 × 8 each side"), p.moves.drop(3).map { it.target })
        assertTrue(p.moves.drop(3).all { it.optionalSets == 0 })
    }

    @Test fun `phases change on the right Mondays and the last one stays`() {
        fun phase(week: Int) = Plan.day(start, start.plusWeeks(week - 1L)).phase
        assertEquals(listOf(Phase.LEARN, Phase.BUILD, Phase.BUILD, Phase.PUSH, Phase.PUSH, Phase.ADD_MUSCLE, Phase.ADD_MUSCLE, Phase.ADD_MUSCLE), listOf(4, 5, 12, 13, 26, 27, 52, 80).map(::phase))
    }

    @Test fun `side moves keep their sets in every later phase`() {
        val a = day(2027, 4, 9)
        assertEquals(listOf(3, 3, 3, 3, 2, 2), a.moves.map { it.sets })
    }

    @Test fun `Saturday is optional only in weeks 1 to 4`() {
        assertTrue(day(2027, 1, 30).optional); assertFalse(day(2027, 2, 6).optional); assertFalse(day(2027, 1, 29).optional)
        assertEquals(3, Plan.fullWeek(4)); assertEquals(4, Plan.fullWeek(5))
    }

    @Test fun `tuesday and thursday are posture and a 35 minute walk`() {
        listOf(5, 7).forEach { assertEquals(35, day(2027, 1, it).walkMinutes); assertEquals(4, day(2027, 1, it).posture.size) }
    }

    // ---- Motivation ----

    @Test fun `100 different short lines, 25 for each kind of day`() {
        assertEquals(4, Motivation.lines.size)
        assertTrue(Motivation.lines.values.all { it.size == 25 })
        val all = Motivation.lines.values.flatten()
        assertEquals(100, all.toSet().size)
        all.forEach { assertTrue("Too long: $it", it.split(' ').size <= 12) }
    }

    @Test fun `no line comes back before all lines of its kind were used`() {
        val shown = mutableListOf<String>()
        for (i in 0 until 7 * 110L) {
            val date = start.plusDays(i); val kind = DayKind.of(date)
            val own = Motivation.lines.getValue(kind)
            val line = Motivation.pick(kind, Facts(date), shown, shown.lastOrNull())
            assertTrue(line in own)
            val before = shown.filter { it in own }
            assertFalse("$line repeated too early", line in before.takeLast(before.size % 25))
            shown += line
        }
    }

    @Test fun `lines from real progress are true and short`() {
        val monday = LocalDate.of(2027, 1, 18)
        assertEquals("You did 4 workouts last week.", Motivation.fromProgress(DayKind.A, Facts(monday, workoutsLastWeek = 4)))
        assertEquals("You did 1 workout last week.", Motivation.fromProgress(DayKind.A, Facts(monday, workoutsLastWeek = 1)))
        assertEquals("Missed yesterday? Today still counts.", Motivation.fromProgress(DayKind.A, Facts(monday, 4, missedYesterday = true)))
        assertNull(Motivation.fromProgress(DayKind.A, Facts(monday)))
        Plan.recorded.forEach {
            val line = Motivation.fromProgress(DayKind.A, Facts(monday.plusDays(4), improved = it.name to "24 to 27 reps in all"))!!
            assertTrue(line, line.split(' ').size <= 12)
        }
    }

    @Test fun `a skipped optional Saturday is not a missed day`() {
        fun missed(d: LocalDate) = Stats.facts(start, d, emptyList(), emptyList()).missedYesterday
        assertFalse(missed(LocalDate.of(2027, 1, 10))); assertTrue(missed(LocalDate.of(2027, 1, 9))); assertFalse(missed(start))
    }

    // ---- Numbers ----

    private val row = Planned(Plan.move("one_arm_dumbbell_row"), 3, 0, 8, 12, false)
    private fun set(day: Long, i: Int, kg: Double?, reps: Int, done: Boolean = true) = SetEntry(day, "one_arm_dumbbell_row", i, kg, reps = reps, done = done)

    @Test fun `first time uses the lower starting weight, later the last numbers`() {
        val first = Stats.prefill(row, emptyList(), emptyList(), 0, 10, null)
        assertEquals(8.0, first.kg!!, 0.0); assertEquals(8, first.reps)
        val last = Stats.lastTime(listOf(set(3, 0, 8.0, 9), set(7, 0, 10.0, 11), set(7, 1, 10.0, 9)), row.move.id, 10)
        assertEquals(listOf(11, 9, 9), (0..2).map { Stats.prefill(row, last, emptyList(), it, 10, 8..12).reps })
        assertEquals(10.0, Stats.prefill(row, last, emptyList(), 2, 10, 8..12).kg!!, 0.0)
        // A new weight today is kept for the next set.
        assertEquals(12.0, Stats.prefill(row, last, listOf(set(10, 0, 12.0, 8)), 1, 10, 8..12).kg!!, 0.0)
    }

    @Test fun `lower starting weights are the ones in the plan`() {
        assertEquals(mapOf("one_arm_dumbbell_row" to 8.0, "overhead_press" to 4.0, "side_raise" to 2.0, "goblet_squat" to 8.0, "romanian_deadlift" to 6.0),
            Plan.recorded.filter { it.startKg != null }.associate { it.id to it.startKg })
        assertEquals(20, Stats.prefill(Planned(Plan.move("plank"), 3, 0, 20, 40, false), emptyList(), emptyList(), 0, 1, null).seconds)
    }

    @Test fun `new rep range caps old reps`() {
        val push = row.copy(min = 6, max = 10)
        assertEquals(10, Stats.prefill(push, listOf(set(3, 0, 10.0, 12)), emptyList(), 0, 10, 8..12).reps)
    }

    @Test fun `more weight is suggested only when every set is at the top`() {
        assertTrue(Stats.reachedTop(row, List(3) { set(1, it, 8.0, 12) }))
        assertFalse(Stats.reachedTop(row, List(3) { set(1, it, 8.0, if (it == 2) 11 else 12) }))
        assertFalse(Stats.reachedTop(row, List(2) { set(1, it, 8.0, 12) }))
        assertFalse(Stats.reachedTop(Planned(Plan.move("dead_bug"), 3, 0, 8, 8, false), List(3) { SetEntry(1, "dead_bug", it, reps = 8, done = true) }))
    }

    @Test fun `what got better`() {
        assertEquals("8 to 10 kg", Stats.better(listOf(set(1, 0, 8.0, 12)), listOf(set(2, 0, 10.0, 8))))
        assertEquals("9 to 11 reps", Stats.better(listOf(set(1, 0, 8.0, 9)), listOf(set(2, 0, 8.0, 11))))
        assertNull(Stats.better(listOf(set(1, 0, 8.0, 9)), listOf(set(2, 0, 7.5, 12))))
        assertNull(Stats.better(emptyList(), listOf(set(2, 0, 7.5, 12))))
    }

    @Test fun `target line`() {
        fun t(d: LocalDate) = Stats.target(start, Plan.weightTargets, d)
        assertEquals(74.4, t(start), .001); assertEquals(71.0, t(start.plusMonths(3)), .001)
        assertEquals(69.5, t(start.plusMonths(6)), .001); assertEquals(70.0, t(start.plusMonths(12)), .001); assertEquals(70.0, t(start.plusMonths(20)), .001)
    }

    // ---- Timers ----

    @Test fun `chin tuck is 10 holds of 5 seconds with 3 between`() {
        assertEquals(77, ChinTuck.TOTAL)
        assertEquals(ChinTuck.Step(1, true, 5), ChinTuck.at(0)); assertEquals(ChinTuck.Step(1, false, 3), ChinTuck.at(5_000))
        assertEquals(ChinTuck.Step(2, true, 5), ChinTuck.at(8_000)); assertEquals(ChinTuck.Step(10, true, 1), ChinTuck.at(76_999))
    }

    @Test fun `next reminder`() {
        val t = LocalTime.of(6, 30)
        assertEquals(LocalDateTime.of(2027, 1, 4, 6, 30), Reminder.next(LocalDateTime.of(2027, 1, 1, 9, 0), t, start))
        assertEquals(LocalDateTime.of(2027, 1, 5, 6, 30), Reminder.next(LocalDateTime.of(2027, 1, 4, 6, 30), t, start))
        assertEquals(LocalDateTime.of(2027, 1, 6, 6, 30), Reminder.next(LocalDateTime.of(2027, 1, 6, 6, 29), t, start))
    }
}
