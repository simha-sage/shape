package com.simhasage.shape.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.simhasage.shape.Keys
import com.simhasage.shape.Prefs
import com.simhasage.shape.R
import com.simhasage.shape.ShapeApp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

private val writeLock = Mutex()

/** Saves in the order of the taps, and keeps going if the screen closes. Call it from a click. */
fun ShapeApp.save(work: suspend ShapeApp.() -> Unit) {
    scope.launch(Dispatchers.Main.immediate, CoroutineStart.UNDISPATCHED) { writeLock.withLock { work() } }
}

/** Today's date. It is checked again when the app is opened and once a minute. */
@Composable
fun rememberToday(app: ShapeApp): LocalDate? {
    val owner = LocalLifecycleOwner.current
    return produceState<LocalDate?>(null, app, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { value = app.repo.today(); delay(60_000) }
        }
    }.value
}

@Composable
fun Root(app: ShapeApp) {
    val prefsFlow = remember(app) { app.repo.prefs }
    val prefs by prefsFlow.collectAsStateWithLifecycle(null as Prefs?)
    val today = rememberToday(app)
    Box(Modifier.fillMaxSize().background(Night)) {
        val p = prefs
        when {
            p == null || today == null -> Unit
            !p.onboarded -> Onboarding { app.save { repo.set(Keys.ONBOARDED, "true") } }
            else -> Main(app, p, today)
        }
    }
}

@Composable
private fun Main(app: ShapeApp, prefs: Prefs, today: LocalDate) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // The open workout: its day, or null. A preview shows the moves but saves nothing.
    var openDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var preview by rememberSaveable { mutableStateOf(false) }

    AnimatedContent(
        openDay, label = "screen",
        transitionSpec = {
            if (targetState != null) (slideInVertically { it / 6 } + fadeIn()) togetherWith fadeOut()
            else fadeIn() togetherWith (slideOutVertically { it / 6 } + fadeOut())
        },
    ) { day ->
        if (day != null) {
            SessionScreen(app, prefs, LocalDate.ofEpochDay(day), preview) { openDay = null }
        } else {
            BackHandler(tab != 0) { tab = 0 }
            Scaffold(
                containerColor = Night,
                bottomBar = {
                    NavigationBar(containerColor = Panel) {
                        listOf("Today" to R.drawable.ic_today, "Progress" to R.drawable.ic_progress, "Settings" to R.drawable.ic_settings)
                            .forEachIndexed { i, (name, icon) ->
                                NavigationBarItem(
                                    tab == i, { tab = i }, { Ic(icon, null, Modifier.size(28.dp)) },
                                    label = { Text(name, style = MaterialTheme.typography.labelMedium) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color.White, selectedTextColor = Cream, indicatorColor = Green,
                                        unselectedIconColor = Soft, unselectedTextColor = Soft,
                                    ),
                                )
                            }
                    }
                },
            ) { pad ->
                AnimatedContent(tab, Modifier.padding(pad), { fadeIn() togetherWith fadeOut() }, label = "tab") { t ->
                    when (t) {
                        0 -> TodayScreen(app, prefs, today) { d, look ->
                            if (!look) app.save { repo.startSession(d) }
                            preview = look
                            openDay = d.toEpochDay()
                        }
                        1 -> ProgressScreen(app, prefs, today)
                        else -> SettingsScreen(app, prefs)
                    }
                }
            }
        }
    }
}
