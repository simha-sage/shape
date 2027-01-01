package com.simhasage.shape

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ShapeApp : Application() {
    /** Lives as long as the app, so a tap is saved even if the screen closes at once. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db by lazy { ShapeDb.open(this) }
    val repo by lazy { Repo(db.dao()) }
    val timers by lazy { Timers(this, repo, scope) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        scope.launch {
            timers.restore()
            Reminder.schedule(this@ShapeApp)
        }
    }
}
