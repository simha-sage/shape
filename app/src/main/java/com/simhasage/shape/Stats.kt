package com.simhasage.shape

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Sums and comparisons. No Android code here, so it is easy to test. */
object Stats {
    fun kg(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(java.util.Locale.US, v)

    fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun finishedInWeek(sessions: List<Session>, anyDay: LocalDate, match: (DayKind) -> Boolean): Int {
        val first = monday(anyDay).toEpochDay()
        return sessions.count { it.finishedAt != null && it.day in first..first + 6 && match(DayKind.valueOf(it.kind)) }
    }

    /** The sets of the last time this move was done before [day]. */
    fun lastTime(done: List<SetEntry>, moveId: String, day: Long): List<SetEntry> {
        val before = done.filter { it.moveId == moveId && it.done && it.day < day }
        val last = before.maxOfOrNull { it.day } ?: return emptyList()
        return before.filter { it.day == last }.sortedBy { it.setIndex }
    }

    /** The numbers a set starts with: last time's, or the lower starting values the first time. */
    fun prefill(p: Planned, last: List<SetEntry>, today: List<SetEntry>, index: Int, day: Long, lastRange: IntRange?): SetEntry {
        today.firstOrNull { it.setIndex == index }?.let { return it }
        val m = p.move
        // An earlier set of today is the best guess for the weight or band of the next one.
        val earlier = today.filter { it.setIndex < index && it.done }.maxByOrNull { it.setIndex }
        val from = last.firstOrNull { it.setIndex == index } ?: last.lastOrNull()
        val newRange = lastRange != null && lastRange != p.min..p.max
        return SetEntry(
            day, m.id, index,
            kg = when (m.record) {
                Record.KG_REPS -> earlier?.kg ?: from?.kg ?: m.startKg
                Record.REPS_OPTIONAL_KG -> if (earlier != null) earlier.kg else from?.kg
                else -> null
            },
            band = if (m.record == Record.BAND_REPS) earlier?.band ?: from?.band ?: m.startBand else null,
            reps = if (m.record == Record.SECONDS) null else (from?.reps ?: p.min).let { if (newRange) it.coerceIn(p.min, p.max) else it },
            seconds = if (m.record == Record.SECONDS) from?.seconds ?: p.min else null,
        )
    }

    /** True when every planned set reached the top number. Moves with one fixed number have no top to reach. */
    fun reachedTop(p: Planned, sets: List<SetEntry>): Boolean {
        if (p.min == p.max) return false
        val done = sets.filter { it.done && it.setIndex < p.sets }
        return done.size >= p.sets && done.all { (if (p.move.record == Record.SECONDS) it.seconds else it.reps) ?: 0 >= p.max }
    }

    fun nextTime(p: Planned): String {
        val all = "Every set reached ${p.max}"
        return when (p.move.record) {
            Record.KG_REPS -> "$all. Use a little more weight next time."
            Record.REPS_OPTIONAL_KG -> "$all. Hold a little more weight next time."
            Record.BAND_REPS, Record.REPS -> "$all. Add a rep next time."
            Record.SECONDS -> "$all seconds, the top of your plan."
            Record.TICK -> ""
        }
    }

    /** What got better since the time before, e.g. "8 to 10 kg". Null if nothing did. */
    fun better(before: List<SetEntry>, now: List<SetEntry>): String? {
        if (before.isEmpty() || now.isEmpty()) return null
        val kg0 = before.maxOf { it.kg ?: 0.0 }
        val kg1 = now.maxOf { it.kg ?: 0.0 }
        if (kg1 > kg0) return if (kg0 == 0.0) "now with ${kg(kg1)} kg" else "${kg(kg0)} to ${kg(kg1)} kg"
        if (kg1 < kg0) return null
        // Fewer reps are not "worse" or "better" when the band changed.
        if (before.mapNotNull { it.band }.toSet() != now.mapNotNull { it.band }.toSet()) return null
        val s0 = before.maxOf { it.seconds ?: 0 }
        val s1 = now.maxOf { it.seconds ?: 0 }
        if (s1 > s0) return "$s0 to $s1 seconds"
        val r0 = before.maxOf { it.reps ?: 0 }
        val r1 = now.maxOf { it.reps ?: 0 }
        if (r1 > r0) return "$r0 to $r1 reps"
        val t0 = before.sumOf { it.reps ?: 0 }
        val t1 = now.sumOf { it.reps ?: 0 }
        // Compare totals only for the same number of sets, so the jump from 2 to 3 sets is not a "gain".
        if (before.size == now.size && t1 > t0) return "$t0 to $t1 reps in all"
        return null
    }

    fun facts(start: LocalDate, date: LocalDate, sessions: List<Session>, done: List<SetEntry>): Facts {
        val y = date.minusDays(1)
        val yPlan = Plan.day(start, y)
        val missed = !y.isBefore(start) && !yPlan.optional && sessions.none { it.day == y.toEpochDay() && it.finishedAt != null }
        val lastWeek = date.minusWeeks(1)
        val improved = Plan.day(start, date).moves.firstNotNullOfOrNull { p ->
            val now = lastTime(done, p.move.id, date.toEpochDay())
            val day = now.firstOrNull()?.day ?: return@firstNotNullOfOrNull null
            better(lastTime(done, p.move.id, day), now)?.takeIf { it.split(' ').size <= 5 }?.let { p.move.name to it }
        }
        return Facts(
            date,
            workoutsLastWeek = finishedInWeek(sessions, lastWeek) { it.workout },
            walksLastWeek = finishedInWeek(sessions, lastWeek) { it == DayKind.WALK },
            missedYesterday = missed,
            workoutsTotal = sessions.count { it.finishedAt != null && DayKind.valueOf(it.kind).workout },
            improved = improved,
        )
    }

    /** The target on any date: straight lines between the target months. Flat after 12 months. */
    fun target(start: LocalDate, points: List<Pair<Long, Double>>, date: LocalDate): Double {
        val at = points.map { (m, v) -> ChronoUnit.DAYS.between(start, start.plusMonths(m)).toDouble() to v }
        val x = ChronoUnit.DAYS.between(start, date).toDouble()
        if (x <= at.first().first) return at.first().second
        val i = at.indexOfFirst { it.first >= x }
        if (i < 0) return at.last().second
        val (x0, v0) = at[i - 1]
        val (x1, v1) = at[i]
        return v0 + (v1 - v0) * (x - x0) / (x1 - x0)
    }
}
