package com.simhasage.shape

import androidx.annotation.DrawableRes
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What is recorded for each set of a move. */
enum class Record { TICK, KG_REPS, REPS, BAND_REPS, REPS_OPTIONAL_KG, SECONDS }

data class Pic(val label: String, @DrawableRes val res: Int)

data class Move(
    val id: String,
    val name: String,
    /** Full sets, as printed in the PDF. */
    val sets: Int,
    val min: Int,
    val max: Int,
    val record: Record,
    val works: String,
    val steps: List<String>,
    val breathe: String,
    val avoid: String,
    /** The last line in the PDF box, with its own label, e.g. "Too hard?" */
    val tipLabel: String,
    val tip: String,
    val right: List<Pic>,
    val wrong: List<Pic>,
    val eachSide: Boolean = false,
    /** "kg" or "kg each hand". */
    val eachHand: Boolean = false,
    val startKg: Double? = null,
    val startWith: String? = null,
    val startBand: String? = null,
)

enum class Phase(val title: String, val weeks: String) {
    LEARN("Learn", "Weeks 1–4"),
    BUILD("Build", "Weeks 5–12"),
    PUSH("Push", "Weeks 13–26"),
    ADD_MUSCLE("Add muscle", "Weeks 27–52");

    companion object {
        fun of(week: Int) = when {
            week <= 4 -> LEARN
            week <= 12 -> BUILD
            week <= 26 -> PUSH
            else -> ADD_MUSCLE
        }
    }
}

enum class DayKind(val title: String, val workout: Boolean) {
    A("Workout A", true),
    B("Workout B", true),
    WALK("Brisk walk", false),
    SUNDAY("Easy walk and check", false);

    companion object {
        fun of(date: LocalDate) = when (date.dayOfWeek!!) {
            DayOfWeek.MONDAY, DayOfWeek.FRIDAY -> A
            DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY -> B
            DayOfWeek.TUESDAY, DayOfWeek.THURSDAY -> WALK
            DayOfWeek.SUNDAY -> SUNDAY
        }
    }
}

/** A move with the sets and reps that count for one phase. */
data class Planned(val move: Move, val sets: Int, val optionalSets: Int, val min: Int, val max: Int, val heavier: Boolean) {
    val target: String
        get() {
            if (move.id == "chin_tuck") return "10 × 5-second hold"
            val range = if (min == max) "$min" else "$min–$max"
            val unit = if (move.record == Record.SECONDS) " seconds" else ""
            val side = if (move.eachSide) " each side" else ""
            return "$sets × $range$unit$side" + if (heavier) ", heavier" else ""
        }
}

data class DayPlan(
    val date: LocalDate,
    val week: Int,
    val phase: Phase,
    val kind: DayKind,
    val posture: List<Move>,
    val moves: List<Planned>,
    val walkMinutes: Int?,
    val bodyCheck: Boolean,
    val totalMinutes: Int,
    val optional: Boolean,
)

object Plan {
    val DEFAULT_START: LocalDate = LocalDate.of(2027, 1, 4)
    const val WORKOUTS_A_WEEK = 4

    fun week(start: LocalDate, date: LocalDate): Int =
        (Math.floorDiv(ChronoUnit.DAYS.between(start, date), 7L) + 1).toInt()

    /** Workouts that make a full week. */
    fun fullWeek(week: Int) = if (Phase.of(week) == Phase.LEARN) 3 else WORKOUTS_A_WEEK

    fun planned(move: Move, index: Int, phase: Phase): Planned = when {
        phase == Phase.LEARN -> Planned(move, 2, 0, move.min, move.max, false)
        phase == Phase.BUILD || index >= 3 -> Planned(move, move.sets, 0, move.min, move.max, false)
        else -> Planned(move, 3, 1, 6, 10, true)
    }

    fun day(start: LocalDate, date: LocalDate): DayPlan {
        val week = week(start, date)
        val phase = Phase.of(week)
        val kind = DayKind.of(date)
        val list = when (kind) {
            DayKind.A -> workoutA
            DayKind.B -> workoutB
            else -> emptyList()
        }
        return DayPlan(
            date, week, phase, kind,
            posture = if (kind == DayKind.SUNDAY) emptyList() else posture,
            moves = list.mapIndexed { i, m -> planned(m, i, phase) },
            walkMinutes = when (kind) { DayKind.WALK -> 35; DayKind.SUNDAY -> 30; else -> null },
            bodyCheck = kind == DayKind.SUNDAY,
            totalMinutes = when (kind) { DayKind.A -> 50; DayKind.B, DayKind.WALK -> 45; DayKind.SUNDAY -> 30 },
            optional = phase == Phase.LEARN && date.dayOfWeek == DayOfWeek.SATURDAY,
        )
    }

    private fun startFinish(a: Int, b: Int) = listOf(Pic("Start", a), Pic("Finish", b))
    private fun wrong(a: Int) = listOf(Pic("Wrong", a))

    val posture = listOf(
        Move(
            "chin_tuck", "Chin tuck", 1, 10, 10, Record.TICK, "Deep neck muscles",
            listOf(
                "Stand or sit tall with your eyes level.",
                "Slide your head straight back, as if making a double chin.",
                "Hold for 5 seconds, then relax.",
            ),
            "Normally. Don’t hold your breath.",
            "Tilting your head up or down.",
            "Anywhere:", "Do 5 each time you get up from sitting.",
            startFinish(R.drawable.chin_tuck_start, R.drawable.chin_tuck_finish), wrong(R.drawable.chin_tuck_wrong),
        ),
        Move(
            "wall_angel", "Wall angel", 2, 10, 10, Record.TICK, "Upper back, shoulders",
            listOf(
                "Stand with your hips, upper back and head on a wall, feet about 10 cm forward.",
                "Put your arms on the wall with your elbows bent.",
                "Slide them up as far as you can, then back down.",
            ),
            "Out as you slide up, in as you come down.",
            "Arching your back so your arms leave the wall.",
            "Too hard?", "Lie on the floor and do the same move.",
            startFinish(R.drawable.wall_angel_start, R.drawable.wall_angel_finish), wrong(R.drawable.wall_angel_wrong),
        ),
        Move(
            "face_down_y_raise", "Face-down Y raise", 2, 10, 10, Record.TICK, "Upper back, rear shoulders",
            listOf(
                "Lie face down, arms in a Y shape, thumbs up.",
                "Lift your arms and chest a little, using your upper back.",
                "Hold for 2 seconds, then lower.",
            ),
            "Out as you lift, in as you lower.",
            "Throwing your head back.",
            "Too hard?", "Lift only your arms.",
            startFinish(R.drawable.face_down_y_raise_start, R.drawable.face_down_y_raise_finish), wrong(R.drawable.face_down_y_raise_wrong),
        ),
        Move(
            "bird_dog", "Bird dog", 2, 8, 8, Record.TICK, "Core, glutes, back",
            listOf(
                "Hands under your shoulders, knees under your hips.",
                "Stretch one arm forward and the opposite leg back.",
                "Hold for 3 seconds with your hips level, then change sides.",
            ),
            "Out as you reach, in as you return.",
            "Lifting the leg too high and dipping your back.",
            "Too hard?", "Move only the arm or only the leg.",
            startFinish(R.drawable.bird_dog_start, R.drawable.bird_dog_finish), wrong(R.drawable.bird_dog_wrong),
            eachSide = true,
        ),
    )

    val workoutA = listOf(
        Move(
            "one_arm_dumbbell_row", "One-arm dumbbell row", 3, 8, 12, Record.KG_REPS,
            "Upper back, sides of the back, rear shoulders",
            listOf(
                "Put one hand on a stool or bed. Lean forward with a flat back, from head to hips.",
                "Let the dumbbell hang straight under your shoulder.",
                "Pull your elbow back towards your hip.",
                "Hold 1 second, then lower for 2 seconds.",
            ),
            "Out as you pull, in as you lower.",
            "Rounding your back or dropping your head; twisting or jerking to lift the weight.",
            "No dumbbell?", "Use a loaded backpack.",
            startFinish(R.drawable.one_arm_dumbbell_row_start, R.drawable.one_arm_dumbbell_row_finish), wrong(R.drawable.one_arm_dumbbell_row_wrong),
            eachSide = true, startKg = 8.0, startWith = "8–10 kg",
        ),
        Move(
            "push_up", "Push-up", 3, 8, 12, Record.REPS, "Chest, front shoulders, back of the arms",
            listOf(
                "Place your hands a little wider than your shoulders. Keep one straight line from head to heels.",
                "Tighten your belly and hips.",
                "Lower until your chest is just above the floor, elbows at about 45 degrees.",
                "Push the floor away.",
            ),
            "In as you lower, out as you push.",
            "Letting your hips sag or stick up; pointing your elbows straight out to the sides.",
            "Too hard?", "Put your hands on a table or bed.",
            startFinish(R.drawable.push_up_start, R.drawable.push_up_finish), wrong(R.drawable.push_up_wrong),
        ),
        Move(
            "band_pulldown", "Band pulldown", 3, 10, 12, Record.BAND_REPS, "Sides of the back, upper back",
            listOf(
                "Fix the band over a locked door with a door anchor. Kneel facing it, arms up.",
                "Pull your elbows down towards your ribs, chest up.",
                "Squeeze your shoulder blades for 1 second.",
                "Let the band rise slowly.",
            ),
            "Out as you pull, in as it rises.",
            "Leaning far back; lifting your shoulders to your ears.",
            "Safety:", "Use the side where the door opens away from you. Tug the band hard before you start.",
            startFinish(R.drawable.band_pulldown_start, R.drawable.band_pulldown_finish), wrong(R.drawable.band_pulldown_wrong),
            startWith = "Medium band", startBand = "Medium",
        ),
        Move(
            "overhead_press", "Overhead press", 3, 8, 12, Record.KG_REPS, "Shoulders, back of the arms",
            listOf(
                "Stand tall. Hold the dumbbells at ear height, palms forward.",
                "Tighten your belly and hips.",
                "Push up until your arms are almost straight.",
                "Lower slowly to ear height.",
            ),
            "Out as you push, in as you lower.",
            "Arching your lower back; pushing your head forward.",
            "Too hard?", "Press one arm at a time, or sit on a stool.",
            startFinish(R.drawable.overhead_press_start, R.drawable.overhead_press_finish), wrong(R.drawable.overhead_press_wrong),
            eachHand = true, startKg = 4.0, startWith = "4–6 kg each",
        ),
        Move(
            "side_raise", "Side raise", 2, 12, 15, Record.KG_REPS, "Side of the shoulders",
            listOf(
                "Stand tall with light dumbbells by your sides, elbows slightly bent.",
                "Lift your arms out to the sides.",
                "Stop at shoulder height.",
                "Lower for 3 seconds.",
            ),
            "Out as you lift, in as you lower.",
            "Lifting above your shoulders with a shrug; swinging your body.",
            "No dumbbells?", "Use 1- or 2-litre water bottles.",
            startFinish(R.drawable.side_raise_start, R.drawable.side_raise_finish), wrong(R.drawable.side_raise_wrong),
            eachHand = true, startKg = 2.0, startWith = "2–3 kg each",
        ),
        Move(
            "band_pull_apart", "Band pull-apart", 2, 12, 15, Record.BAND_REPS, "Upper back, rear shoulders",
            listOf(
                "Hold the band in front of you at shoulder height, arms straight.",
                "Pull it apart until your arms are out to the sides.",
                "Squeeze your shoulder blades for 1 second.",
                "Return slowly.",
            ),
            "Out as you pull, in as you return.",
            "Pulling at face height with raised shoulders; bending your elbows to cheat.",
            "Too hard?", "Hold the band wider, or use a lighter one.",
            startFinish(R.drawable.band_pull_apart_start, R.drawable.band_pull_apart_finish), wrong(R.drawable.band_pull_apart_wrong),
            startWith = "Light band", startBand = "Light",
        ),
    )

    val workoutB = listOf(
        Move(
            "goblet_squat", "Goblet squat", 3, 8, 12, Record.KG_REPS, "Front of the thighs, glutes",
            listOf(
                "Hold one dumbbell upright at your chest. Feet a little wider than your hips, toes slightly out.",
                "Sit down and back. Your knees follow your toes.",
                "Go down until your thighs are about level with the floor, chest up.",
                "Push through your whole foot to stand.",
            ),
            "In as you go down, out as you stand.",
            "Rounding your back or lifting your heels; letting your knees fall inward.",
            "Too hard?", "Sit down to a stool, then stand up.",
            startFinish(R.drawable.goblet_squat_start, R.drawable.goblet_squat_finish), wrong(R.drawable.goblet_squat_wrong),
            startKg = 8.0, startWith = "8–10 kg",
        ),
        Move(
            "romanian_deadlift", "Romanian deadlift", 3, 8, 12, Record.KG_REPS, "Back of the thighs, glutes",
            listOf(
                "Stand tall, dumbbells in front of your thighs, knees slightly bent.",
                "Push your hips straight back.",
                "Slide the dumbbells close to your legs until they pass your knees and you feel a stretch.",
                "Push your hips forward to stand.",
            ),
            "In as you go down, out as you stand.",
            "Rounding your back; letting the dumbbells drift away from your legs.",
            "Learn it:", "Stand one foot-length from a wall and touch it with your hips.",
            startFinish(R.drawable.romanian_deadlift_start, R.drawable.romanian_deadlift_finish), wrong(R.drawable.romanian_deadlift_wrong),
            eachHand = true, startKg = 6.0, startWith = "6–10 kg each",
        ),
        Move(
            "glute_bridge", "Glute bridge", 3, 12, 15, Record.REPS_OPTIONAL_KG, "Glutes, back of the thighs",
            listOf(
                "Lie on your back, knees bent, feet flat and hip-width apart.",
                "Press through your heels and lift your hips.",
                "Stop when knees, hips and shoulders make a straight line. Squeeze for 2 seconds.",
                "Lower slowly.",
            ),
            "Out as you lift, in as you lower.",
            "Arching your lower back at the top; pushing through your toes.",
            "Too easy?", "Hold a dumbbell on your hips.",
            startFinish(R.drawable.glute_bridge_start, R.drawable.glute_bridge_finish), wrong(R.drawable.glute_bridge_wrong),
        ),
        Move(
            "plank", "Plank", 3, 20, 40, Record.SECONDS, "Core",
            listOf(
                "Put your elbows under your shoulders, forearms flat.",
                "Step your feet back and make one straight line.",
                "Tighten your belly and glutes. Look at the floor.",
                "Stop when your hips start to drop.",
            ),
            "Slow and steady. Don’t hold your breath.",
            "Letting your hips sag; lifting your hips too high.",
            "Too hard?", "Keep your knees on the floor.",
            listOf(Pic("Hold", R.drawable.plank_hold)),
            listOf(Pic("Hips too low", R.drawable.plank_hips_too_low), Pic("Hips too high", R.drawable.plank_hips_too_high)),
        ),
        Move(
            "dead_bug", "Dead bug", 3, 8, 8, Record.REPS, "Core",
            listOf(
                "Lie on your back, arms up, hips and knees bent at 90 degrees.",
                "Press your lower back into the mat.",
                "Slowly lower one arm behind you and stretch out the opposite leg.",
                "Come back and change sides.",
            ),
            "Out as you lower, in as you come back.",
            "Letting your lower back lift off the mat; moving fast.",
            "Too hard?", "Move only your legs, one heel at a time.",
            startFinish(R.drawable.dead_bug_start, R.drawable.dead_bug_finish), wrong(R.drawable.dead_bug_wrong),
            eachSide = true,
        ),
    )

    val all = posture + workoutA + workoutB
    val recorded = workoutA + workoutB
    fun move(id: String) = all.first { it.id == id }

    /** The Safety box from the PDF. */
    val safety = listOf(
        "See a doctor before you start if you have diabetes, a heart, kidney or joint problem, or take regular medicine.",
        "Stop and get medical help for chest pain, fainting, or pain or numbness running down an arm or leg.",
        "Sharp joint pain: use less weight or skip that move. Sore muscles for a day or two are normal.",
    )

    /** Target weight in kg by month from the start date. */
    val weightTargets = listOf(0L to 74.4, 3L to 71.0, 6L to 69.5, 12L to 70.0)
    /** Target change in waist, in cm, from the first measurement. */
    val waistTargets = listOf(0L to 0.0, 3L to -4.0, 6L to -7.0, 12L to -8.0)
}
