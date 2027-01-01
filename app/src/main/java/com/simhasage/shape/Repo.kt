package com.simhasage.shape

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalTime

object Keys {
    const val START = "start"
    const val REST = "rest"
    const val REMINDER_ON = "reminder_on"
    const val REMINDER_TIME = "reminder_time"
    const val SOUND = "sound"
    const val ONBOARDED = "onboarded"
    const val TIMER = "timer"
}

const val WALK = "walk"

data class Prefs(
    val start: LocalDate = Plan.DEFAULT_START,
    val restSeconds: Int = 75,
    val reminderOn: Boolean = true,
    val reminderTime: LocalTime = LocalTime.of(6, 30),
    val sound: Boolean = true,
    val onboarded: Boolean = false,
) {
    companion object {
        fun from(rows: List<Setting>): Prefs {
            val m = rows.associate { it.name to it.value }
            val d = Prefs()
            return Prefs(
                m[Keys.START]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: d.start,
                m[Keys.REST]?.toIntOrNull()?.coerceIn(60, 90) ?: d.restSeconds,
                m[Keys.REMINDER_ON]?.toBooleanStrictOrNull() ?: d.reminderOn,
                m[Keys.REMINDER_TIME]?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: d.reminderTime,
                m[Keys.SOUND]?.toBooleanStrictOrNull() ?: d.sound,
                m[Keys.ONBOARDED] == "true",
            )
        }
    }
}

class Repo(val dao: ShapeDao, private val now: () -> Long = System::currentTimeMillis) {
    private val lineLock = Mutex()
    private val sessionLock = Mutex()

    val prefs: Flow<Prefs> = dao.settings().map { Prefs.from(it) }.distinctUntilChanged()
    suspend fun prefsNow() = Prefs.from(dao.allSettings())
    suspend fun set(name: String, value: String) = dao.put(Setting(name, value))

    /** Today's line. It is chosen once a day and then stays the same. Null before the plan starts. */
    suspend fun lineFor(date: LocalDate): String? = lineLock.withLock {
        val start = prefsNow().start
        if (date.isBefore(start)) return null
        val lines = dao.allLines()
        lines.firstOrNull { it.day == date.toEpochDay() }?.let { return it.text }
        val facts = Stats.facts(start, date, dao.allSessions(), dao.allSets().filter { it.done })
        val last = lines.lastOrNull { it.day < date.toEpochDay() }?.text
        val text = Motivation.pick(DayKind.of(date), facts, lines.map { it.text }, last)
        dao.put(DayLine(date.toEpochDay(), text))
        text
    }

    suspend fun startSession(date: LocalDate) = sessionLock.withLock {
        if (dao.session(date.toEpochDay()) == null)
            dao.put(Session(date.toEpochDay(), DayKind.of(date).name, now()))
    }

    private suspend fun plan(day: Long) = Plan.day(prefsNow().start, LocalDate.ofEpochDay(day))

    suspend fun saveSet(e: SetEntry) = dao.put(e)

    /** Saves a finished set. Returns true when more work is left today, so a rest makes sense. */
    suspend fun finishSet(e: SetEntry): Boolean {
        dao.put(e.copy(done = true, doneAt = now()))
        val all = allSetsDone(e.day)
        if (all) finish(e.day)
        return !all
    }

    suspend fun undoSet(e: SetEntry) {
        dao.put(e.copy(done = false, doneAt = null))
        if (dao.doneSetsOn(e.day).isEmpty()) reopen(e.day)
    }

    private suspend fun allSetsDone(day: Long): Boolean {
        val done = dao.doneSetsOn(day)
        return plan(day).moves.all { p -> done.count { it.moveId == p.move.id && it.setIndex < p.sets } >= p.sets }
    }

    suspend fun tick(day: Long, item: String, on: Boolean) {
        if (on) dao.put(Tick(day, item)) else dao.untick(day, item)
        if (item == WALK) if (on) finish(day) else reopen(day)
    }

    /** A day counts as finished when its walk is done, or at least one set of its workout. */
    suspend fun finishWorkout(day: Long) {
        if (dao.session(day)?.finishedAt == null && dao.doneSetsOn(day).isNotEmpty()) finish(day)
    }

    private suspend fun finish(day: Long) = sessionLock.withLock {
        dao.session(day)?.let { dao.put(it.copy(finishedAt = now())) }
        Unit
    }

    private suspend fun reopen(day: Long) = sessionLock.withLock {
        dao.session(day)?.let { dao.put(it.copy(finishedAt = null)) }
        Unit
    }

    suspend fun saveBody(day: Long, weight: Double?, waist: Double?) = dao.put(BodyCheck(day, weight, waist))

    /** After midnight, an open workout from yesterday evening stays "today" for a few hours. */
    suspend fun today(): LocalDate {
        val real = LocalDate.now()
        val open = dao.session(real.minusDays(1).toEpochDay())
        return if (open != null && open.finishedAt == null && now() - open.startedAt < 4 * 3_600_000L) real.minusDays(1) else real
    }

    suspend fun backup(): String = Backup.write(dao.everything())

    suspend fun restore(d: Backup.Data) {
        val keep = dao.allSettings().filter { it.name == Keys.ONBOARDED }
        dao.replaceAll(d.copy(settings = d.settings + keep))
    }
}
