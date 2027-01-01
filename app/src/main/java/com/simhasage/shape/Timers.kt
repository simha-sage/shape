package com.simhasage.shape

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

enum class TimerKind { REST, CHIN_TUCK, PLANK, WALK }

/** One running timer. The end time is saved, so it survives when the phone closes the app. */
data class RunningTimer(
    val kind: TimerKind,
    val startedAt: Long,
    val endsAt: Long,
    val day: Long,
    /** Plank only: the set that is marked done when the time is up. */
    val setIndex: Int = 0,
) {
    val total get() = endsAt - startedAt

    fun toJson(): String = JSONObject().put("kind", kind.name).put("startedAt", startedAt)
        .put("endsAt", endsAt).put("day", day).put("setIndex", setIndex).toString()

    companion object {
        fun fromJson(s: String): RunningTimer? = runCatching {
            JSONObject(s).run { RunningTimer(TimerKind.valueOf(getString("kind")), getLong("startedAt"), getLong("endsAt"), getLong("day"), getInt("setIndex")) }
        }.getOrNull()
    }
}

/** Chin tuck: 10 holds of 5 seconds with 3 seconds between. */
object ChinTuck {
    const val HOLDS = 10
    const val HOLD = 5
    const val BETWEEN = 3
    const val TOTAL = HOLDS * HOLD + (HOLDS - 1) * BETWEEN

    data class Step(val number: Int, val holding: Boolean, val secondsLeft: Int)

    fun at(elapsedMs: Long): Step {
        val ms = elapsedMs.coerceIn(0, TOTAL * 1000L - 1)
        val cycle = (HOLD + BETWEEN) * 1000L
        val inside = ms % cycle
        val number = (ms / cycle).toInt() + 1
        return if (inside < HOLD * 1000L) Step(number, true, ceilSeconds(HOLD * 1000L - inside))
        else Step(number, false, ceilSeconds(cycle - inside))
    }
}

fun ceilSeconds(ms: Long): Int = ((ms.coerceAtLeast(0) + 999) / 1000).toInt()

class Timers(private val context: Context, private val repo: Repo, private val scope: CoroutineScope) {
    private val lock = Mutex()
    private val state = MutableStateFlow<RunningTimer?>(null)
    val running: StateFlow<RunningTimer?> = state
    private var watcher: Job? = null
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val wake = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "shape:timer").apply { setReferenceCounted(false) }

    /** Called when the app opens, and after a restart of the phone. */
    suspend fun restore() {
        val t = lock.withLock {
            val saved = repo.dao.setting(Keys.TIMER)?.let(RunningTimer::fromJson) ?: return
            if (state.value != saved) arm(saved)
            saved
        }
        if (t.endsAt <= System.currentTimeMillis()) finish(t.endsAt)
    }

    suspend fun start(kind: TimerKind, seconds: Int, day: Long, setIndex: Int = 0) = lock.withLock {
        val now = System.currentTimeMillis()
        save(RunningTimer(kind, now, now + seconds * 1000L, day, setIndex))
    }

    suspend fun startRest(day: Long) = start(TimerKind.REST, repo.prefsNow().restSeconds, day)

    suspend fun addSeconds(s: Int) = lock.withLock {
        state.value?.let { save(it.copy(endsAt = it.endsAt + s * 1000L)) }
        Unit
    }

    suspend fun stop() = lock.withLock { clear() }

    /**
     * The time is up. The alarm and the open app both call this; only the first call for a timer counts.
     */
    suspend fun finish(endsAt: Long) {
        val t = lock.withLock {
            val saved = repo.dao.setting(Keys.TIMER)?.let(RunningTimer::fromJson)
            if (saved == null || saved.endsAt != endsAt) return
            clear()
            saved
        }
        // Much too late (the phone was off): keep the result but stay quiet.
        val late = System.currentTimeMillis() - t.endsAt > 60_000
        if (!late) {
            if (!Notifications.appInFront) Notifications.timerDone(context, t.kind)
            Ringer.ring(context, repo.prefsNow().sound)
        }
        when (t.kind) {
            TimerKind.PLANK -> {
                val seconds = (t.total / 1000).toInt()
                val more = repo.finishSet(SetEntry(t.day, "plank", t.setIndex, seconds = seconds))
                if (more && !late) startRest(t.day)
            }
            TimerKind.WALK -> repo.tick(t.day, WALK, true)
            TimerKind.REST, TimerKind.CHIN_TUCK -> Unit
        }
    }

    private suspend fun save(t: RunningTimer) {
        repo.dao.put(Setting(Keys.TIMER, t.toJson()))
        arm(t)
    }

    private fun arm(t: RunningTimer) {
        state.value = t
        // An alarm-clock alarm is exact and also rings in deep sleep.
        alarms.setAlarmClock(AlarmManager.AlarmClockInfo(t.endsAt, Notifications.openApp(context)), alarmIntent(t.endsAt))
        Notifications.timerRunning(context, t)
        val left = t.endsAt - System.currentTimeMillis()
        if (t.kind != TimerKind.WALK && left > 0) wake.acquire(left + 5_000)
        watcher?.cancel()
        watcher = scope.launch {
            if (t.kind == TimerKind.CHIN_TUCK) launch { chinTuckBeeps(t) }
            delay(t.endsAt - System.currentTimeMillis())
            scope.launch { finish(t.endsAt) }
        }
    }

    private suspend fun chinTuckBeeps(t: RunningTimer) {
        val sound = repo.prefsNow().sound
        for (i in 0 until ChinTuck.HOLDS - 1) {
            val begin = t.startedAt + i * (ChinTuck.HOLD + ChinTuck.BETWEEN) * 1000L
            for ((at, res) in listOf(
                begin + ChinTuck.HOLD * 1000L to R.raw.hold_end,
                begin + (ChinTuck.HOLD + ChinTuck.BETWEEN) * 1000L to R.raw.hold_start,
            )) {
                val wait = at - System.currentTimeMillis()
                if (wait < -500) continue
                delay(wait)
                Ringer.tick(context, sound, res)
            }
        }
    }

    private suspend fun clear() {
        repo.dao.removeSetting(Keys.TIMER)
        state.value = null
        watcher?.cancel()
        alarms.cancel(alarmIntent(0))
        Notifications.cancelRunning(context)
        if (wake.isHeld) wake.release()
    }

    private fun alarmIntent(endsAt: Long): PendingIntent = PendingIntent.getBroadcast(
        context, 1, Intent(context, TimerReceiver::class.java).putExtra(EXTRA_END, endsAt),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object { const val EXTRA_END = "endsAt" }
}

/** Runs [work] with the phone kept awake, for at most the time Android allows. */
internal fun BroadcastReceiver.async(context: Context, work: suspend (ShapeApp) -> Unit) {
    val pending = goAsync()
    val app = context.applicationContext as ShapeApp
    app.scope.launch {
        try { work(app) } finally { pending.finish() }
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = async(context) { app ->
        app.timers.finish(intent.getLongExtra(Timers.EXTRA_END, 0))
        delay(1_500) // let the beep end before the phone may sleep again
    }
}
