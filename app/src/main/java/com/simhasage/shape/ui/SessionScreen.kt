package com.simhasage.shape.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simhasage.shape.BodyCheck
import com.simhasage.shape.ChinTuck
import com.simhasage.shape.DayKind
import com.simhasage.shape.DayPlan
import com.simhasage.shape.Move
import com.simhasage.shape.Phase
import com.simhasage.shape.Pic
import com.simhasage.shape.Plan
import com.simhasage.shape.Planned
import com.simhasage.shape.Prefs
import com.simhasage.shape.R
import com.simhasage.shape.Record
import com.simhasage.shape.RunningTimer
import com.simhasage.shape.SetEntry
import com.simhasage.shape.ShapeApp
import com.simhasage.shape.Stats
import com.simhasage.shape.Tick
import com.simhasage.shape.TimerKind
import com.simhasage.shape.WALK
import com.simhasage.shape.ceilSeconds
import kotlinx.coroutines.delay
import java.time.LocalDate

private sealed interface Step {
    data class Posture(val move: Move) : Step
    data class Sets(val plan: Planned) : Step
    data class Walk(val minutes: Int, val easy: Boolean) : Step
    data object Body : Step
    data object Summary : Step
}

private fun steps(plan: DayPlan, preview: Boolean): List<Step> = buildList {
    plan.posture.forEach { add(Step.Posture(it)) }
    plan.moves.forEach { add(Step.Sets(it)) }
    plan.walkMinutes?.let { add(Step.Walk(it, plan.kind == DayKind.SUNDAY)) }
    if (plan.bodyCheck) add(Step.Body)
    if (!preview) add(Step.Summary)
}

private val Step.title
    get() = when (this) {
        is Step.Posture -> move.name
        is Step.Sets -> plan.move.name
        is Step.Walk -> if (easy) "Easy walk" else "Brisk walk"
        Step.Body -> "Weight and waist"
        Step.Summary -> "Summary"
    }

@Composable
fun SessionScreen(app: ShapeApp, prefs: Prefs, date: LocalDate, preview: Boolean, close: () -> Unit) {
    val day = date.toEpochDay()
    val plan = remember(prefs.start, date) { Plan.day(prefs.start, date) }
    val steps = remember(plan, preview) { steps(plan, preview) }
    val sets by remember(day) { app.repo.dao.setsOn(day) }.collectAsStateWithLifecycle(null as List<SetEntry>?)
    val ticks by remember(day) { app.repo.dao.ticksOn(day) }.collectAsStateWithLifecycle(null as List<Tick>?)
    val body by remember { app.repo.dao.bodyChecks() }.collectAsStateWithLifecycle(null as List<BodyCheck>?)
    val done by remember { app.repo.dao.doneSets() }.collectAsStateWithLifecycle(null as List<SetEntry>?)
    val timer by app.timers.running.collectAsStateWithLifecycle()

    BackHandler(onBack = close)
    val s = sets; val t = ticks; val b = body; val d = done
    if (s == null || t == null || b == null || d == null) return

    fun isDone(x: Step) = when (x) {
        is Step.Posture -> t.any { it.item == x.move.id }
        is Step.Sets -> s.count { it.moveId == x.plan.move.id && it.done && it.setIndex < x.plan.sets } >= x.plan.sets
        is Step.Walk -> t.any { it.item == WALK }
        Step.Body -> b.any { it.day == day }
        Step.Summary -> false
    }
    // Open at the first thing that is not done yet.
    var index by rememberSaveable(day, preview) {
        mutableIntStateOf(if (preview) 0 else steps.indexOfFirst { !isDone(it) }.coerceAtLeast(0))
    }
    index = index.coerceIn(steps.indices)
    val go = { to: Int -> index = to.coerceIn(steps.indices) }
    KeepScreenOn(!preview && steps[index] !is Step.Walk)

    Column(Modifier.fillMaxSize().background(Night).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                steps.forEachIndexed { i, x ->
                    val fill by animateFloatAsState(if (isDone(x)) 1f else 0f, label = "bar")
                    Box(Modifier.weight(1f).height(if (i == index) 10.dp else 6.dp).align(Alignment.CenterVertically).clip(CircleShape).background(if (i == index) Soft else Line)) {
                        Box(Modifier.fillMaxWidth(fill).height(10.dp).background(LightGreen))
                    }
                }
            }
            RoundButton(R.drawable.ic_close, "Close", Modifier.padding(start = 10.dp), 52.dp, color = Color.Transparent, onClick = close)
        }
        AnimatedContent(
            index, Modifier.weight(1f), label = "step",
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it / 2 * side } + fadeIn()) togetherWith (slideOutHorizontally { -it / 2 * side } + fadeOut())
            },
        ) { i ->
            val nav = Nav(steps.getOrNull(i + 1)?.title, i > 0, { go(i - 1) }, { go(i + 1) }, close)
            when (val step = steps[i]) {
                is Step.Posture -> PostureStep(app, day, step.move, isDone(step), timer, preview, nav)
                is Step.Sets -> SetsStep(app, prefs, day, step.plan, s.filter { it.moveId == step.plan.move.id }, d, timer, preview, nav)
                is Step.Walk -> WalkStep(app, day, step, isDone(step), timer, preview, nav)
                Step.Body -> BodyStep(app, day, b, preview, nav)
                Step.Summary -> SummaryStep(app, plan, d, t, nav)
            }
        }
    }
}

private class Nav(val nextTitle: String?, val hasBack: Boolean, val back: () -> Unit, val next: () -> Unit, val close: () -> Unit)

@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** Arrows on both sides of the main button, in reach of one thumb. */
@Composable
private fun BottomRow(nav: Nav, content: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    RoundButton(R.drawable.ic_back, "Move before", enabled = nav.hasBack, size = 56.dp, onClick = nav.back)
    Box(Modifier.weight(1f)) { content() }
    RoundButton(R.drawable.ic_next, "Next move", enabled = nav.nextTitle != null, size = 56.dp, onClick = nav.next)
}

@Composable
private fun StepLayout(panel: @Composable () -> Unit, content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val most = maxHeight * .62f
    Column {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            Arrangement.spacedBy(14.dp),
        ) { content() }
        Column(
            Modifier.fillMaxWidth().heightIn(max = most).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Panel)
                .animateContentSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
            Arrangement.spacedBy(8.dp),
        ) { panel() }
    }
}

@Composable
private fun PreviewPanel(nav: Nav) = BottomRow(nav) {
    if (nav.nextTitle != null) BigButton("Next: ${nav.nextTitle}", Modifier.fillMaxWidth(), quiet = true, onClick = nav.next)
    else BigButton("Close", Modifier.fillMaxWidth(), quiet = true, onClick = nav.close)
}

// ---- One move: pictures and words from the PDF ----

@Composable
private fun MoveDetails(move: Move, target: String) {
    val type = MaterialTheme.typography
    Column {
        Text(move.name, style = type.headlineMedium)
        Text(target, color = LightGreen, style = type.titleMedium)
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(Muscle))
            Text("Works: ${move.works}", color = Soft, style = type.bodySmall)
        }
    }
    var playing by rememberSaveable(move.id) { mutableStateOf(false) }
    var mistake by rememberSaveable(move.id) { mutableStateOf(false) }

    AnimatedContent(playing, label = "pictures", transitionSpec = { fadeIn() togetherWith fadeOut() }) { play ->
        if (play) MovingPicture(move.right[0], move.right[1])
        else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            move.right.forEach { Picture(it, Modifier.weight(1f)) }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        if (move.right.size == 2) SmallButton(if (playing) "Stop" else "Show moving", if (playing) R.drawable.ic_pause else R.drawable.ic_play, Modifier.weight(1f)) { playing = !playing }
        SmallButton(if (mistake) "Hide wrong" else "Show wrong", null, Modifier.weight(1f)) { mistake = !mistake }
    }
    AnimatedVisibility(mistake) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            move.wrong.forEach { Picture(it, Modifier.weight(1f, fill = true)) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        move.steps.forEachIndexed { i, s ->
            Row {
                Text("${i + 1}.", Modifier.padding(end = 10.dp), color = LightGreen, style = type.bodyLarge, fontWeight = FontWeight.Bold)
                Text(s, style = type.bodyLarge)
            }
        }
    }
    Card {
        Labelled("Breathe:", move.breathe)
        move.startWith?.let { Labelled("Start with:", it) }
        Labelled("Avoid:", move.avoid)
        Labelled(move.tipLabel, move.tip)
    }
}

@Composable
private fun Labelled(label: String, text: String) = Text(
    buildAnnotatedString {
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = LightGreen)) { append("$label ") }
        append(text)
    },
    style = MaterialTheme.typography.bodyLarge,
)

@Composable
private fun SmallButton(text: String, icon: Int?, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(PanelHigh).clickable(onClick = onClick).padding(10.dp, 8.dp),
    Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    icon?.let { Ic(it, null, Modifier.size(24.dp), LightGreen) }
    Text(text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun Picture(pic: Pic, modifier: Modifier = Modifier) = Image(
    painterResource(pic.res), pic.label,
    modifier.clip(RoundedCornerShape(16.dp)).background(Cream), contentScale = ContentScale.FillWidth,
)

/** Start and Finish fade into each other, in a slow loop. */
@Composable
private fun MovingPicture(start: Pic, finish: Pic) {
    val loop = rememberInfiniteTransition(label = "move")
    val shown by loop.animateFloat(
        0f, 1f, label = "finish",
        animationSpec = infiniteRepeatable(keyframes { durationMillis = 1900; 0f at 0; 0f at 700; 1f at 1200; 1f at 1900 }, RepeatMode.Reverse),
    )
    Box(Modifier.fillMaxWidth()) {
        Picture(start, Modifier.fillMaxWidth())
        Picture(finish, Modifier.fillMaxWidth().alpha(shown))
    }
}

// ---- Timers ----

/** The time left in milliseconds, for a smooth ring. It is always worked out from the saved end time. */
@Composable
private fun timeLeft(t: RunningTimer): Long = produceState(t.endsAt - System.currentTimeMillis(), t) {
    while (true) withInfiniteAnimationFrameMillis { value = (t.endsAt - System.currentTimeMillis()).coerceAtLeast(0) }
}.value

@Composable
private fun TimerRing(t: RunningTimer, big: Boolean = false, text: (Long) -> Pair<String, String?> = { clock(ceilSeconds(it)) to null }) {
    val left = timeLeft(t)
    val (main, small) = text(left)
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Ring(left.toFloat() / t.total, Modifier.size(if (big) 290.dp else 190.dp), if (big) 16.dp else 12.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                small?.let { Text(it, color = LightGreen, style = MaterialTheme.typography.titleMedium) }
                Text(main, fontSize = if (big) 76.sp else 58.sp, lineHeight = if (big) 80.sp else 62.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RestPanel(app: ShapeApp, t: RunningTimer, nav: Nav, moveDone: Boolean, message: String?) {
    // A fast second tap on "Set done" must not skip the rest.
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(600); ready = true }
    Text("Rest", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = Soft, style = MaterialTheme.typography.titleMedium)
    TimerRing(t)
    message?.let { Message(it) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        BigButton("+15 s", Modifier.weight(1f), quiet = true) { if (ready) app.save { timers.addSeconds(15) } }
        BigButton("Skip", Modifier.weight(1f), quiet = moveDone) { if (ready) app.save { timers.stop() } }
    }
    if (moveDone && nav.nextTitle != null) BigButton("Next: ${nav.nextTitle}", Modifier.fillMaxWidth()) { if (ready) nav.next() }
}

@Composable
private fun Message(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), color = LightGreen,
    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
)

// ---- Posture moves: only a tick ----

@Composable
private fun PostureStep(app: ShapeApp, day: Long, move: Move, done: Boolean, timer: RunningTimer?, preview: Boolean, nav: Nav) = StepLayout(
    panel = {
        val chin = timer?.takeIf { it.kind == TimerKind.CHIN_TUCK && move.id == "chin_tuck" }
        when {
            preview -> PreviewPanel(nav)
            chin != null -> {
                TimerRing(chin) { left ->
                    val s = ChinTuck.at(chin.total - left)
                    "${s.secondsLeft}" to if (s.holding) "Hold ${s.number} of ${ChinTuck.HOLDS}" else "Relax"
                }
                BigButton("Stop", Modifier.fillMaxWidth(), quiet = true) { app.save { timers.stop() } }
            }
            else -> {
                if (move.id == "chin_tuck" && !done) BigButton("Start 10 holds", Modifier.fillMaxWidth()) {
                    app.save { timers.start(TimerKind.CHIN_TUCK, ChinTuck.TOTAL, day) }
                }
                if (done) TextButton({ app.save { repo.tick(day, move.id, false) } }, Modifier.fillMaxWidth()) { Text("Remove tick", color = Soft, style = MaterialTheme.typography.bodySmall) }
                BottomRow(nav) {
                    if (done) BigButton("Next: ${nav.nextTitle}", Modifier.fillMaxWidth(), onClick = nav.next)
                    else BigButton("Tick as done", Modifier.fillMaxWidth(), quiet = move.id == "chin_tuck") {
                        app.save { repo.tick(day, move.id, true) }
                        nav.next()
                    }
                }
            }
        }
    },
) { MoveDetails(move, Plan.planned(move, 9, Phase.BUILD).target) }

// ---- Workout moves: one row per set ----

@Composable
private fun SetsStep(
    app: ShapeApp, prefs: Prefs, day: Long, p: Planned, saved: List<SetEntry>, allDone: List<SetEntry>,
    timer: RunningTimer?, preview: Boolean, nav: Nav,
) {
    val move = p.move
    val last = remember(allDone, move.id, day) { Stats.lastTime(allDone, move.id, day) }
    val lastPlan = remember(last, prefs.start) {
        last.firstOrNull()?.let { l -> Plan.day(prefs.start, LocalDate.ofEpochDay(l.day)).moves.firstOrNull { it.move.id == move.id } }
    }
    // Numbers changed on this screen. They are shown at once and saved in the background.
    val changed = remember(day, move.id) { mutableStateMapOf<Int, SetEntry>() }
    fun entry(i: Int): SetEntry {
        val row = saved.firstOrNull { it.setIndex == i }
        val base = changed[i] ?: Stats.prefill(p, last, saved, i, day, lastPlan?.let { it.min..it.max })
        return base.copy(done = row?.done == true, doneAt = row?.doneAt)
    }
    val entries = List(p.sets + p.optionalSets) { entry(it) }
    val complete = entries.take(p.sets).all { it.done }
    val next = entries.indexOfFirst { !it.done }.takeIf { it in 0 until p.sets }
    var picked by remember(move.id, next) { mutableStateOf<Int?>(null) }
    val current = picked ?: next
    val reached = Stats.reachedTop(p, entries)

    fun change(e: SetEntry) { changed[e.setIndex] = e; app.save { repo.saveSet(e) } }
    fun finish(e: SetEntry) {
        changed[e.setIndex] = e
        picked = null
        app.save { if (repo.finishSet(e)) timers.startRest(day) else timers.stop() }
    }

    StepLayout(
        panel = {
            val rest = timer?.takeIf { it.kind == TimerKind.REST }
            val plank = timer?.takeIf { it.kind == TimerKind.PLANK && move.id == "plank" }
            when {
                preview -> PreviewPanel(nav)
                plank != null -> {
                    TimerRing(plank) { clock(ceilSeconds(it)) to "Set ${plank.setIndex + 1}" }
                    BigButton("Stop here", Modifier.fillMaxWidth(), quiet = true) {
                        val held = ((System.currentTimeMillis() - plank.startedAt) / 1000).toInt().coerceIn(1, 600)
                        app.save { timers.stop() }
                        change(entry(plank.setIndex).copy(seconds = held))
                    }
                }
                rest != null -> RestPanel(app, rest, nav, complete, if (reached) Stats.nextTime(p) else null)
                else -> {
                    if (entries.none { it.done } && lastPlan != null && Stats.reachedTop(lastPlan, last) && move.record in setOf(Record.KG_REPS, Record.REPS_OPTIONAL_KG))
                        Message("Last time every set reached ${lastPlan.max}. Use a little more weight.")
                    entries.forEachIndexed { i, e ->
                        SetRow(p, e, i, i == current, { picked = i }, ::change)
                    }
                    if (reached) Message(Stats.nextTime(p))
                    val e = current?.let { entries[it] }
                    if (move.record == Record.SECONDS && e != null && !e.done) BigButton("Start ${e.seconds} seconds", Modifier.fillMaxWidth()) {
                        changed[e.setIndex] = e
                        app.save { timers.start(TimerKind.PLANK, e.seconds ?: p.min, day, e.setIndex) }
                    }
                    BottomRow(nav) {
                        when {
                            e == null -> BigButton("Next: ${nav.nextTitle}", Modifier.fillMaxWidth(), onClick = nav.next)
                            e.done -> BigButton("Set ${e.setIndex + 1}: not done", Modifier.fillMaxWidth(), quiet = true) { picked = null; app.save { repo.undoSet(e) } }
                            else -> BigButton("Set ${e.setIndex + 1} done", Modifier.fillMaxWidth(), quiet = move.record == Record.SECONDS) { finish(e) }
                        }
                    }
                }
            }
        },
    ) { MoveDetails(move, p.target) }}

@Composable
private fun SetRow(p: Planned, e: SetEntry, index: Int, open: Boolean, pick: () -> Unit, change: (SetEntry) -> Unit) {
    val type = MaterialTheme.typography
    val optional = index >= p.sets
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (open) PanelHigh else Color.Transparent)
            .clickable(!open, onClick = pick).padding(horizontal = 10.dp, vertical = if (open) 8.dp else 4.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Set ${index + 1}" + if (optional) " (optional)" else "", Modifier.weight(1f), style = type.titleMedium, color = if (open || e.done) Cream else Soft)
            if (!open) Text(numbers(p.move, e), Modifier.padding(end = 10.dp), style = type.titleMedium, color = if (e.done) LightGreen else Soft)
            DoneMark(e.done, size = 30.dp)
        }
        if (open) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            val m = p.move
            when (m.record) {
                Record.KG_REPS, Record.REPS_OPTIONAL_KG -> {
                    val kg = e.kg ?: 0.0
                    fun set(v: Double) = change(e.copy(kg = v.coerceIn(0.0, 200.0).takeIf { it > 0 || m.record == Record.KG_REPS }))
                    Stepper(
                        if (e.kg == null) "None" else Stats.kg(kg), if (m.eachHand) "kg each hand" else "kg", "weight", Modifier.weight(1f),
                        { set(kg - .5) }, { set(kg + .5) },
                    )
                }
                Record.BAND_REPS -> Stepper(
                    e.band ?: "", "band", "band strength", Modifier.weight(1f),
                    { change(e.copy(band = "Light")) }, { change(e.copy(band = "Medium")) },
                )
                else -> Unit
            }
            if (m.record == Record.SECONDS) {
                val s = e.seconds ?: p.min
                Stepper("$s", "seconds", "time", Modifier.weight(1f), { change(e.copy(seconds = (s - 5).coerceAtLeast(5))) }, { change(e.copy(seconds = (s + 5).coerceAtMost(600))) })
            } else {
                val r = e.reps ?: p.min
                Stepper("$r", if (m.eachSide) "reps each side" else "reps", "reps", Modifier.weight(1f), { change(e.copy(reps = (r - 1).coerceAtLeast(0))) }, { change(e.copy(reps = (r + 1).coerceAtMost(200))) })
            }
        }
    }
}

private fun numbers(m: Move, e: SetEntry): String = when (m.record) {
    Record.SECONDS -> "${e.seconds} s"
    Record.BAND_REPS -> "${e.band} × ${e.reps}"
    else -> if (e.kg != null) "${Stats.kg(e.kg)} kg × ${e.reps}" else "${e.reps} reps"
}

// ---- Walk ----

@Composable
private fun WalkStep(app: ShapeApp, day: Long, step: Step.Walk, done: Boolean, timer: RunningTimer?, preview: Boolean, nav: Nav) {
    val t = timer?.takeIf { it.kind == TimerKind.WALK }
    StepLayout(
        panel = {
            when {
                preview -> PreviewPanel(nav)
                t != null -> {
                    BigButton("Walk done", Modifier.fillMaxWidth()) { app.save { timers.stop(); repo.tick(day, WALK, true) } }
                    BigButton("Stop timer", Modifier.fillMaxWidth(), quiet = true) { app.save { timers.stop() } }
                }
                done -> {
                    TextButton({ app.save { repo.tick(day, WALK, false) } }, Modifier.fillMaxWidth()) { Text("Remove tick", color = Soft, style = MaterialTheme.typography.bodySmall) }
                    BottomRow(nav) { BigButton("Next: ${nav.nextTitle}", Modifier.fillMaxWidth(), onClick = nav.next) }
                }
                else -> {
                    BigButton("Start ${step.minutes} minutes", Modifier.fillMaxWidth()) { app.save { timers.start(TimerKind.WALK, step.minutes * 60, day) } }
                    BottomRow(nav) { BigButton("Walk done", Modifier.fillMaxWidth(), quiet = true) { app.save { repo.tick(day, WALK, true) } } }
                }
            }
        },
    ) {
        val type = MaterialTheme.typography
        Text(if (step.easy) "Easy walk" else "Brisk walk", style = type.headlineMedium)
        Text("${step.minutes} minutes", color = LightGreen, style = type.titleMedium)
        Box(Modifier.fillMaxWidth().padding(top = 20.dp), Alignment.Center) {
            when {
                t != null -> TimerRing(t, big = true)
                else -> Ring(if (done) 1f else 0f, Modifier.size(290.dp), 16.dp) {
                    if (done) DoneMark(true, size = 110.dp) else Text(clock(step.minutes * 60), fontSize = 70.sp, lineHeight = 76.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (t != null) Text("You can lock the phone. It will beep and vibrate at the end.", Modifier.fillMaxWidth(), color = Soft, textAlign = TextAlign.Center, style = type.bodyMedium)
    }
}

// ---- Sunday: weight and waist ----

internal fun number(text: String, range: ClosedFloatingPointRange<Double>): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in range }

@Composable
private fun BodyStep(app: ShapeApp, day: Long, all: List<BodyCheck>, preview: Boolean, nav: Nav) {
    val own = all.firstOrNull { it.day == day }
    var weight by rememberSaveable(day) { mutableStateOf(own?.weightKg?.let(Stats::kg) ?: "") }
    var waist by rememberSaveable(day) { mutableStateOf(own?.waistCm?.let(Stats::kg) ?: "") }
    val w = number(weight, 30.0..250.0)
    val c = number(waist, 40.0..200.0)
    val ok = (w != null || weight.isBlank()) && (c != null || waist.isBlank()) && (w != null || c != null)
    val focus = LocalFocusManager.current
    StepLayout(
        panel = {
            if (preview) PreviewPanel(nav) else BottomRow(nav) {
                BigButton("Save", Modifier.fillMaxWidth(), enabled = ok) {
                    focus.clearFocus()
                    app.save { repo.saveBody(day, w, c) }
                    nav.next()
                }
            }
        },
    ) {
        val type = MaterialTheme.typography
        Text("Weight and waist", style = type.headlineMedium)
        Text("Weigh yourself before breakfast and measure your waist at the navel.", style = type.bodyLarge)
        val before = all.lastOrNull { it.day < day }
        NumberField("Weight in kg", weight, !preview, before?.weightKg) { weight = it }
        NumberField("Waist in cm", waist, !preview, before?.waistCm) { waist = it }
    }
}

@Composable
private fun NumberField(label: String, value: String, enabled: Boolean, last: Double?, change: (String) -> Unit) = OutlinedTextField(
    value, { if (it.length <= 6) change(it) }, Modifier.fillMaxWidth(), enabled,
    textStyle = MaterialTheme.typography.headlineMedium,
    label = { Text(label, style = MaterialTheme.typography.bodySmall) },
    supportingText = last?.let { { Text("Last time: ${Stats.kg(it)}", style = MaterialTheme.typography.bodySmall) } },
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
    shape = RoundedCornerShape(18.dp),
    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LightGreen, focusedLabelColor = LightGreen, cursorColor = LightGreen),
)

// ---- End ----

@Composable
private fun SummaryStep(app: ShapeApp, plan: DayPlan, allDone: List<SetEntry>, ticks: List<Tick>, nav: Nav) {
    val day = plan.date.toEpochDay()
    LaunchedEffect(day) { app.save { repo.finishWorkout(day) } }
    val sessions by remember { app.repo.dao.sessions() }.collectAsStateWithLifecycle(emptyList())
    val session = sessions.firstOrNull { it.day == day }
    val mine = allDone.filter { it.day == day }
    val better = remember(allDone, plan) {
        plan.moves.mapNotNull { p ->
            Stats.better(Stats.lastTime(allDone, p.move.id, day), mine.filter { it.moveId == p.move.id })?.let { p.move.name to it }
        }
    }
    val type = MaterialTheme.typography
    StepLayout(panel = { BottomRow(nav) { BigButton("Close", Modifier.fillMaxWidth(), onClick = nav.close) } }) {
        val finished = session?.finishedAt
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            DoneMark(finished != null, size = 56.dp)
            Text(if (finished != null) "Well done" else "Not finished yet", style = type.headlineLarge)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            if (session != null && finished != null) Card(Modifier.weight(1f)) {
                Text("${((finished - session.startedAt) / 60_000).coerceAtLeast(1)} min", style = type.headlineMedium)
                Text("Your time", color = Soft, style = type.bodyMedium)
            }
            Card(Modifier.weight(1f)) {
                if (plan.moves.isNotEmpty()) {
                    val planned = plan.moves.sumOf { it.sets }
                    val extra = mine.count { e -> plan.moves.any { it.move.id == e.moveId && e.setIndex >= it.sets } }
                    Text("${mine.size - extra} of $planned" + if (extra > 0) " + $extra" else "", style = type.headlineMedium)
                    Text("Sets done", color = Soft, style = type.bodyMedium)
                } else {
                    Text(if (ticks.any { it.item == WALK }) "${plan.walkMinutes} min" else "–", style = type.headlineMedium)
                    Text("Walk", color = Soft, style = type.bodyMedium)
                }
            }
        }
        if (plan.moves.isNotEmpty() && mine.isNotEmpty()) Card {
            Text("What got better", color = LightGreen, style = type.titleMedium)
            if (better.isEmpty()) Text(
                if (allDone.none { it.day < day && plan.moves.any { p -> p.move.id == it.moveId } }) "This was the first time. Next time you can compare."
                else "Your numbers are saved for next time.",
                style = type.bodyLarge,
            )
            better.forEach { (name, what) ->
                Column {
                    Text(name, style = type.titleMedium)
                    Text(what, color = LightGreen, style = type.bodyLarge)
                }
            }
        }
    }
}
