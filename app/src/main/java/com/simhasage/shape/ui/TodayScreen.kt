package com.simhasage.shape.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simhasage.shape.DayKind
import com.simhasage.shape.DayPlan
import com.simhasage.shape.Phase
import com.simhasage.shape.Plan
import com.simhasage.shape.Prefs
import com.simhasage.shape.R
import com.simhasage.shape.ShapeApp
import com.simhasage.shape.WALK
import java.time.LocalDate

@Composable
fun TodayScreen(app: ShapeApp, prefs: Prefs, today: LocalDate, open: (LocalDate, preview: Boolean) -> Unit) {
    val first = maxOf(today, prefs.start)
    var shownDay by rememberSaveable(first.toEpochDay()) { mutableLongStateOf(first.toEpochDay()) }
    val shown = LocalDate.ofEpochDay(shownDay)
    LaunchedEffect(today, prefs.start) { app.repo.lineFor(today) }
    val sessions by remember { app.repo.dao.sessions() }.collectAsStateWithLifecycle(emptyList())
    val session = sessions.firstOrNull { it.day == shownDay }
    val started = !today.isBefore(prefs.start)

    Column(Modifier.fillMaxSize()) {
        AnimatedContent(
            shown, Modifier.weight(1f), label = "day",
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it / 3 * side } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 * side } + fadeOut())
            },
        ) { day -> DayContent(app, prefs, Plan.day(prefs.start, day), day == today, started) }

        Row(
            Modifier.fillMaxWidth().padding(16.dp, 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            RoundButton(R.drawable.ic_back, "Day before", enabled = shown > prefs.start) { shownDay-- }
            val isToday = started && shown == today
            BigButton(
                when {
                    !isToday -> "Look at this day"
                    session == null -> "Start"
                    session.finishedAt == null -> "Continue"
                    else -> "Done. Open again"
                },
                Modifier.weight(1f), quiet = !isToday || session?.finishedAt != null,
            ) { open(shown, !isToday) }
            RoundButton(R.drawable.ic_next, "Next day") { shownDay++ }
        }
    }
}

@Composable
private fun DayContent(app: ShapeApp, prefs: Prefs, plan: DayPlan, isToday: Boolean, started: Boolean) {
    val day = plan.date.toEpochDay()
    val line by remember(day) { app.repo.dao.line(day) }.collectAsStateWithLifecycle(null)
    val sets by remember(day) { app.repo.dao.setsOn(day) }.collectAsStateWithLifecycle(emptyList())
    val ticks by remember(day) { app.repo.dao.ticksOn(day) }.collectAsStateWithLifecycle(emptyList())
    val body by remember { app.repo.dao.bodyChecks() }.collectAsStateWithLifecycle(emptyList())
    val type = MaterialTheme.typography

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Column {
            if (isToday) Text("Today", color = LightGreen, style = type.titleMedium)
            Text(plan.date.long(), style = type.headlineLarge)
            Text("Week ${plan.week} · ${plan.phase.title}", color = LightGreen, style = type.titleMedium)
        }
        if (!started) Card(color = Green) {
            Text("Starts on ${prefs.start.long()}", style = type.titleLarge)
            if (plan.date == prefs.start) Text("This is your first day.", style = type.bodyMedium)
        }
        line?.let { Text(it, style = type.titleLarge, color = Cream) }

        Card {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(
                    when (plan.kind) {
                        DayKind.WALK -> "Posture + brisk walk"
                        DayKind.SUNDAY -> plan.kind.title
                        else -> "Posture + ${plan.kind.title}"
                    },
                    Modifier.weight(1f), style = type.titleLarge,
                )
                Text("${plan.totalMinutes} min", color = LightGreen, style = type.titleLarge)
            }
            if (plan.optional) Text("Saturday is optional in weeks 1–4.", color = Soft, style = type.bodyMedium)
        }
        if (plan.posture.isNotEmpty()) Card {
            Text("Posture routine", color = Soft, style = type.bodyMedium)
            plan.posture.forEachIndexed { i, m ->
                Item(i + 1, m.name, Plan.planned(m, 9, Phase.BUILD).target, ticks.any { it.item == m.id })
            }
        }
        if (plan.moves.isNotEmpty()) Card {
            Text(plan.kind.title, color = Soft, style = type.bodyMedium)
            plan.moves.forEachIndexed { i, p ->
                Item(i + 1, p.move.name, p.target, sets.count { it.moveId == p.move.id && it.done && it.setIndex < p.sets } >= p.sets)
            }
        }
        plan.walkMinutes?.let { min ->
            Card {
                Item(null, if (plan.kind == DayKind.SUNDAY) "Easy walk" else "Brisk walk", "$min minutes", ticks.any { it.item == WALK })
                if (plan.bodyCheck) Item(null, "Weight and waist", "Write them down", body.any { it.day == day })
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun Item(number: Int?, name: String, target: String, done: Boolean) = Row(
    Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    val type = MaterialTheme.typography
    if (number != null) Text("$number", color = LightGreen, style = type.titleMedium)
    Column(Modifier.weight(1f)) {
        Text(name, style = type.titleMedium)
        Text(target, color = Soft, style = type.bodyMedium)
    }
    DoneMark(done)
}
