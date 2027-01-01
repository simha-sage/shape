package com.simhasage.shape

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.annotation.RawRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object Notifications {
    private const val RUNNING = "timer_running"
    private const val DONE = "timer_done"
    private const val DAILY = "daily_line"
    private const val ID_TIMER = 1
    private const val ID_DONE = 2
    private const val ID_DAILY = 3

    @Volatile var appInFront = false

    fun createChannels(c: Context) {
        fun channel(id: String, name: String, importance: Int) = NotificationChannel(c.packageName + "." + id, name, importance)
        c.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                channel(RUNNING, "Time left", NotificationManager.IMPORTANCE_LOW),
                // The app itself beeps and vibrates, so this channel has no sound of its own.
                channel(DONE, "Timer finished", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false) },
                channel(DAILY, "Daily line", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun builder(c: Context, channel: String) = NotificationCompat.Builder(c, c.packageName + "." + channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(0xFF1C5F5B.toInt())
        .setContentIntent(openApp(c))
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    @SuppressLint("MissingPermission") // checked right here
    private fun post(c: Context, id: Int, b: NotificationCompat.Builder) {
        val m = NotificationManagerCompat.from(c)
        if (m.areNotificationsEnabled()) m.notify(id, b.build())
    }

    /** Android draws the countdown itself, so it keeps running when the app is closed. */
    fun timerRunning(c: Context, t: RunningTimer) {
        NotificationManagerCompat.from(c).cancel(ID_DONE)
        val left = t.endsAt - System.currentTimeMillis()
        if (left <= 0) return
        post(
            c, ID_TIMER,
            builder(c, RUNNING)
                .setContentTitle(
                    when (t.kind) {
                        TimerKind.REST -> "Rest"
                        TimerKind.CHIN_TUCK -> "Chin tuck"
                        TimerKind.PLANK -> "Plank"
                        TimerKind.WALK -> "Walk"
                    },
                )
                .setContentText("Time left")
                .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
                .setShowWhen(true).setWhen(t.endsAt).setUsesChronometer(true).setChronometerCountDown(true)
                .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
                .setTimeoutAfter(left + 2_000),
        )
    }

    fun cancelRunning(c: Context) = NotificationManagerCompat.from(c).cancel(ID_TIMER)
    fun cancelDone(c: Context) = NotificationManagerCompat.from(c).cancel(ID_DONE)

    fun timerDone(c: Context, kind: TimerKind) = post(
        c, ID_DONE,
        builder(c, DONE)
            .setContentTitle(
                when (kind) {
                    TimerKind.REST -> "Rest is over"
                    TimerKind.CHIN_TUCK -> "Chin tucks finished"
                    TimerKind.PLANK -> "Plank finished"
                    TimerKind.WALK -> "Walk finished"
                },
            )
            .setContentText(if (kind == TimerKind.REST) "Time for the next set." else "Well done.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true),
    )

    fun daily(c: Context, title: String, line: String) = post(
        c, ID_DAILY,
        builder(c, DAILY).setContentTitle(title).setContentText(line)
            .setStyle(NotificationCompat.BigTextStyle().bigText(line)).setAutoCancel(true),
    )
}

/** Beeps with the alarm volume, so it is also heard when the ringer is low. */
object Ringer {
    /** Kept here so that a sound is not cleaned up before it ends. */
    private val playing = java.util.Collections.synchronizedSet(mutableSetOf<MediaPlayer>())

    fun ring(c: Context, sound: Boolean) {
        vibrate(c, VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300, 150, 600), -1))
        if (sound) play(c, R.raw.timer_end)
    }

    fun tick(c: Context, sound: Boolean, @RawRes res: Int) {
        vibrate(c, VibrationEffect.createOneShot(80, VibrationEffect.DEFAULT_AMPLITUDE))
        if (sound) play(c, res)
    }

    private fun vibrate(c: Context, e: VibrationEffect) {
        c.getSystemService(VibratorManager::class.java).defaultVibrator
            .vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
    }

    private fun play(c: Context, @RawRes res: Int) {
        runCatching {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            MediaPlayer.create(c, res, attributes, 0)?.apply {
                playing += this
                setOnCompletionListener { playing -= it; it.release() }
                start()
            }
        }
    }
}
