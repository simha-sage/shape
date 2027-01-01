package com.simhasage.shape.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simhasage.shape.Plan
import com.simhasage.shape.Prefs
import com.simhasage.shape.R
import com.simhasage.shape.Record
import com.simhasage.shape.SetEntry
import com.simhasage.shape.ShapeApp
import com.simhasage.shape.Stats
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

@Composable
fun ProgressScreen(app: ShapeApp, prefs: Prefs, today: LocalDate) {
    val sessions by remember { app.repo.dao.sessions() }.collectAsStateWithLifecycle(emptyList())
    val body by remember { app.repo.dao.bodyChecks() }.collectAsStateWithLifecycle(emptyList())
    val sets by remember { app.repo.dao.doneSets() }.collectAsStateWithLifecycle(emptyList())
    val type = MaterialTheme.typography
    val start = prefs.start
    val end = maxOf(start.plusMonths(12), today)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        Arrangement.spacedBy(14.dp),
    ) {
        Text("Progress", Modifier.padding(start = 4.dp, top = 8.dp), style = type.headlineLarge)

        val week = Plan.week(start, today)
        val count = Stats.finishedInWeek(sessions, today) { it.workout }
        val full = count >= Plan.fullWeek(week)
        Card {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                val part by animateFloatAsState(count / Plan.WORKOUTS_A_WEEK.toFloat(), tween(700), label = "week")
                Ring(part, Modifier.size(104.dp), 11.dp) { Text("$count", style = type.headlineLarge) }
                Column {
                    Text("$count of ${Plan.WORKOUTS_A_WEEK} workouts", style = type.titleLarge)
                    Text(if (full) "Full week" else "This week", color = if (full) LightGreen else Soft, style = type.titleMedium)
                    if (Plan.fullWeek(week) == 3) Text("In weeks 1–4, 3 is a full week.", color = Soft, style = type.bodySmall)
                }
            }
        }

        MonthCard(sessions.filter { it.finishedAt != null }.map { it.day }.toSet(), today, maxOf(today, start))

        ChartCard(
            "Weight", "kg",
            body.mapNotNull { b -> b.weightKg?.let { LocalDate.ofEpochDay(b.day) to it } },
            Plan.weightTargets.map { (m, v) -> start.plusMonths(m) to v }.flatTo(end), start, end,
            "3 months 71 kg, 6 months 69.5 kg, 12 months 70 kg", "Enter your weight on Sunday to see it here.",
        )
        val waist = body.mapNotNull { b -> b.waistCm?.let { LocalDate.ofEpochDay(b.day) to it } }
        ChartCard(
            "Waist", "cm", waist,
            waist.firstOrNull()?.second?.let { first -> Plan.waistTargets.map { (m, v) -> start.plusMonths(m) to first + v }.flatTo(end) } ?: emptyList(),
            start, end,
            waist.firstOrNull()?.second?.let { f -> "3 months ${Stats.kg(f - 4)} cm, 6 months ${Stats.kg(f - 7)} cm, 12 months ${Stats.kg(f - 8)} cm" }
                ?: "4, 7 and 8 cm below your first measurement at 3, 6 and 12 months",
            "Enter your waist on Sunday to see it here.",
        )
        MoveCard(sets, start, today)
        Spacer(Modifier.height(8.dp))
    }
}

/** After the last target month the target stays level. */
private fun List<Pair<LocalDate, Double>>.flatTo(end: LocalDate) = if (last().first < end) this + (end to last().second) else this

@Composable
private fun MonthCard(finished: Set<Long>, today: LocalDate, first: LocalDate) {
    var month by rememberSaveable { mutableStateOf(YearMonth.from(first).toString()) }
    val shown = YearMonth.parse(month)
    val type = MaterialTheme.typography
    Card {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(R.drawable.ic_back, "Month before", size = 48.dp, color = Color.Transparent) { month = shown.minusMonths(1).toString() }
            Text(shown.format(monthYear), Modifier.weight(1f), textAlign = TextAlign.Center, style = type.titleLarge)
            RoundButton(R.drawable.ic_next, "Next month", size = 48.dp, color = Color.Transparent) { month = shown.plusMonths(1).toString() }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Soft, style = type.labelMedium) }
        }
        val blanks = shown.atDay(1).dayOfWeek.value - 1
        (0 until (blanks + shown.lengthOfMonth() + 6) / 7).forEach { w ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { d ->
                    val n = w * 7 + d - blanks + 1
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), Alignment.Center) {
                        if (n in 1..shown.lengthOfMonth()) {
                            val date = shown.atDay(n)
                            val done = date.toEpochDay() in finished
                            Box(
                                Modifier.fillMaxSize().clip(CircleShape).background(if (done) Green else Color.Transparent)
                                    .then(if (date == today) Modifier.border(2.dp, LightGreen, CircleShape) else Modifier)
                                    .semantics { if (done) contentDescription = "${date.format(dayMonth)}, finished" },
                                Alignment.Center,
                            ) { Text("$n", style = type.bodySmall, color = if (done) Color.White else Soft, fontWeight = if (done) FontWeight.Bold else FontWeight.Normal) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveCard(sets: List<SetEntry>, start: LocalDate, today: LocalDate) {
    var id by rememberSaveable { mutableStateOf(Plan.recorded.first().id) }
    val move = Plan.move(id)
    val mine = sets.filter { it.moveId == id }
    val usesKg = move.record == Record.KG_REPS || (move.record == Record.REPS_OPTIONAL_KG && mine.any { it.kg != null })
    val units = buildList {
        if (usesKg) add("kg")
        add(if (move.record == Record.SECONDS) "seconds" else "reps")
    }
    var unit by rememberSaveable(id, usesKg) { mutableStateOf(units.first()) }
    val best = mine.groupBy { it.day }.toSortedMap().mapNotNull { (day, s) ->
        when (unit) {
            "kg" -> s.mapNotNull { it.kg }.maxOrNull()
            "seconds" -> s.mapNotNull { it.seconds }.maxOrNull()?.toDouble()
            else -> s.mapNotNull { it.reps }.maxOrNull()?.toDouble()
        }?.let { LocalDate.ofEpochDay(day) to it }
    }
    val type = MaterialTheme.typography
    Card {
        Text("Best for each move", style = type.titleLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Plan.recorded.forEach { m -> Chip(m.name, m.id == id) { id = m.id } }
        }
        if (units.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            units.forEach { u -> Chip(if (u == "kg") "Weight" else "Reps", u == unit) { unit = u } }
        }
        if (best.isEmpty()) Text("Your best ${if (unit == "kg") "weight" else unit} will show here after the first workout.", color = Soft, style = type.bodyMedium)
        else LineChart(best, emptyList(), start, maxOf(today, start.plusWeeks(12)), if (move.eachHand && unit == "kg") "kg each hand" else unit, move.name)
    }
}

@Composable
private fun Chip(text: String, on: Boolean, click: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(if (on) Green else PanelHigh).clickable(onClick = click).padding(14.dp, 8.dp),
    Alignment.Center,
) { Text(text, style = MaterialTheme.typography.bodySmall, color = if (on) Color.White else Cream) }

@Composable
private fun ChartCard(
    title: String, unit: String, points: List<Pair<LocalDate, Double>>, target: List<Pair<LocalDate, Double>>,
    start: LocalDate, end: LocalDate, targetText: String, empty: String,
) = Card {
    val type = MaterialTheme.typography
    Text(title, style = type.titleLarge)
    if (points.isEmpty()) Text(empty, color = Soft, style = type.bodyMedium)
    if (points.isNotEmpty() || target.isNotEmpty()) LineChart(points, target, start, end, unit, title)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.size(28.dp, 4.dp)) {
            drawLine(Soft, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx())))
        }
        Text("Target: $targetText", color = Soft, style = type.bodySmall)
    }
}

internal fun axis(min: Double, max: Double): List<Double> {
    val span = (max - min).coerceAtLeast(1.0)
    val step = listOf(1.0, 2.0, 5.0, 10.0, 20.0, 50.0, 100.0).firstOrNull { span / it <= 4 } ?: 200.0
    val low = floor(min / step) * step
    val high = (ceil(max / step) * step).let { if (it <= low) low + step else it }
    return generateSequence(low) { it + step }.takeWhile { it <= high + 1e-9 }.toList()
}

/** One line for real numbers, one dashed line for the target. Tap to read a point. */
@Composable
private fun LineChart(
    points: List<Pair<LocalDate, Double>>, target: List<Pair<LocalDate, Double>>, start: LocalDate, end: LocalDate, unit: String, name: String,
) {
    val type = MaterialTheme.typography
    val first = minOf(start, points.firstOrNull()?.first ?: start)
    val days = ChronoUnit.DAYS.between(first, end).coerceAtLeast(1).toFloat()
    val values = points.map { it.second } + target.map { it.second }
    val ticks = axis(values.min(), values.max())
    val measure = rememberTextMeasurer()
    val small = type.labelMedium.copy(color = Soft, fontSize = 14.sp)
    val draw = remember(name, unit) { Animatable(0f) }
    LaunchedEffect(name, unit) { draw.animateTo(1f, tween(900)) }
    var picked by remember(points) { mutableStateOf<Int?>(null) }
    val read = points.getOrNull(picked ?: points.lastIndex)

    if (read != null) Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${Stats.kg(read.second)} $unit", style = type.headlineMedium)
        Text(read.first.format(dayMonth), Modifier.padding(bottom = 4.dp), color = Soft, style = type.bodyMedium)
    }
    val label = if (read == null) "$name chart, no numbers yet" else "$name chart, ${points.size} points, last ${Stats.kg(points.last().second)} $unit"
    val left = 40.dp
    Canvas(
        Modifier.fillMaxWidth().height(210.dp).semantics { contentDescription = label }
            .pointerInput(points, first, days) {
                detectTapGestures { at ->
                    val w = size.width - left.toPx() - 8.dp.toPx()
                    val day = (at.x - left.toPx()) / w * days
                    picked = points.indices.minByOrNull { abs(ChronoUnit.DAYS.between(first, points[it].first) - day) }
                }
            },
    ) {
        val l = left.toPx(); val r = size.width - 8.dp.toPx(); val t = 10.dp.toPx(); val b = size.height - 26.dp.toPx()
        fun x(d: LocalDate) = l + (r - l) * (ChronoUnit.DAYS.between(first, d) / days)
        fun y(v: Double) = (b - (b - t) * ((v - ticks.first()) / (ticks.last() - ticks.first()))).toFloat()
        ticks.forEach { v ->
            drawLine(Line, Offset(l, y(v)), Offset(r, y(v)), 1.dp.toPx())
            val text = measure.measure(Stats.kg(v), small)
            drawText(text, topLeft = Offset(l - 8.dp.toPx() - text.size.width, y(v) - text.size.height / 2))
        }
        val months = ChronoUnit.MONTHS.between(first, end).toInt().coerceAtLeast(1)
        val every = ceil(months / 4.0).toInt().coerceAtLeast(1)
        (0..months step every).forEach { m ->
            val text = measure.measure(first.plusMonths(m.toLong()).format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)), small)
            val cx = x(first.plusMonths(m.toLong())).coerceIn(l, r)
            drawText(text, topLeft = Offset((cx - text.size.width / 2).coerceIn(0f, size.width - text.size.width), b + 7.dp.toPx()))
        }
        fun path(p: List<Pair<LocalDate, Double>>) = Path().apply { p.forEachIndexed { i, (d, v) -> if (i == 0) moveTo(x(d), y(v)) else lineTo(x(d), y(v)) } }
        if (target.size > 1) drawPath(path(target), Soft, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))))
        clipRect(right = l + (size.width - l) * draw.value) {
            if (points.size > 1) drawPath(path(points), LightGreen, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            points.forEachIndexed { i, (d, v) ->
                val on = i == (picked ?: points.lastIndex)
                if (on || points.size <= 8) {
                    val c = Offset(x(d), y(v))
                    drawCircle(Panel, (if (on) 8.dp else 6.dp).toPx(), c)
                    drawCircle(LightGreen, (if (on) 6.dp else 4.dp).toPx(), c)
                }
            }
        }
    }
}
