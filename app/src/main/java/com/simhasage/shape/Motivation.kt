package com.simhasage.shape

import java.time.DayOfWeek
import java.time.LocalDate

/** Real numbers that a line may use. Null or zero means "nothing to say". */
data class Facts(
    val date: LocalDate,
    val workoutsLastWeek: Int = 0,
    val walksLastWeek: Int = 0,
    val missedYesterday: Boolean = false,
    val workoutsTotal: Int = 0,
    /** Move name to "8 to 10 kg", from the last two times of today's workout. */
    val improved: Pair<String, String>? = null,
)

object Motivation {
    private val a = listOf(
        "Start with one set. The rest gets easier.",
        "Your back works for you all day. Train it today.",
        "Pull with care. Every good row counts.",
        "Six moves today. Just think about the first one.",
        "Pick up the dumbbell. The day changes from there.",
        "Slow reps, strong back.",
        "One honest push-up is a fine way to begin.",
        "Good form first. Numbers will follow.",
        "Lift, lower, breathe. That is the whole job.",
        "Give the first move ten minutes of your best attention.",
        "You do not need a perfect day. You need a start.",
        "Steady hands, calm breath, one more set.",
        "Today is for your back, chest and shoulders.",
        "Small weights, done well, still build something.",
        "Put the phone on the floor and begin.",
        "Make the last rep look like the first.",
        "Rest between sets. Then come back ready.",
        "A band, a door, two dumbbells. You have enough.",
        "Nobody has to watch. Your notes will show it.",
        "Write one more workout into your year.",
        "The mat is ready when you are.",
        "Begin slowly. Finish proud.",
        "Each row is a vote for standing tall.",
        "Do today's sets. Leave tomorrow for tomorrow.",
        "Strong is built on ordinary days like this one.",
    )
    private val b = listOf(
        "Legs and core today. Begin with one good squat.",
        "Feet on the floor, chest up, go.",
        "Your legs carry you everywhere. Give them some time today.",
        "Five moves. Take them one by one.",
        "A plank is short. You can stay calm for it.",
        "Sit down, stand up, get stronger.",
        "Move slowly and you will feel more in control.",
        "Hold steady. The timer is on your side.",
        "One set done is already better than none.",
        "Push the floor away and stand tall.",
        "Quiet work today, strong legs later.",
        "Let your breath set the speed.",
        "Start before you feel ready. Ready comes later.",
        "Your only job now is the next set.",
        "Strong hips, steady steps.",
        "Keep it simple: squat, hinge, bridge, plank, dead bug.",
        "Do it well, not fast.",
        "A good base makes everything else easier to build.",
        "Finish this one and enjoy the rest of your day.",
        "Count the reps you do, not the ones you skip.",
        "Today you practise patience with a dumbbell.",
        "The first squat is a warm hello to your legs.",
        "Every session teaches your body the move again.",
        "Keep the promise small: just start the first move.",
        "Work now. Rest well after.",
    )
    private val walk = listOf(
        "Shoes on. The rest is just walking.",
        "Thirty-five minutes, one step at a time.",
        "Walk like you have somewhere good to be.",
        "No weights today. Just you and the road.",
        "Let your arms swing and your mind rest.",
        "A walk is never a wasted half hour.",
        "Look up, look far, keep moving.",
        "Take a new road today and see what is there.",
        "Posture first, then fresh air.",
        "Four small moves, then the door.",
        "Walk tall. Your shoulders know the way back.",
        "Bring a song or bring nothing. Just go.",
        "The first five minutes are the hardest. Then it flows.",
        "Brisk and easy to love: today is a walk.",
        "Your feet can carry a busy mind too.",
        "Step out now and come back lighter in mind.",
        "Every street is part of your gym today.",
        "Keep a good pace and a soft face.",
        "Walk today so the habit stays warm.",
        "Simple days keep a long plan going.",
        "Leave the chair. Meet the day.",
        "A walk with a friend still counts.",
        "Go out, turn around, come home. Done.",
        "You can think about everything or nothing. Just walk.",
        "Today's win is waiting outside the door.",
    )
    private val sunday = listOf(
        "Easy walk today. Then write down two numbers.",
        "One number is only one dot on a long line.",
        "Look at the month, not at the morning.",
        "Walk slowly. This week is complete.",
        "Measure, write, move on. It takes two minutes.",
        "The scale gives a number. You decide the next step.",
        "Sunday is for looking back kindly.",
        "A quiet walk closes the week well.",
        "Numbers go up and down. Your habit stays.",
        "Be curious about the numbers, never hard on yourself.",
        "Rest is part of the plan too.",
        "Think of one thing you did well this week.",
        "Easy pace, open eyes, no rush.",
        "You showed up this week. Write it down.",
        "A new week begins with a calm Sunday.",
        "Same scale, same tape, same calm mind.",
        "Enjoy the easy day. You planned it.",
        "Long plans are made of weeks like this.",
        "Check in with yourself, then let it go.",
        "Take the slow road home today.",
        "Your chart needs one dot. Then the day is yours.",
        "Let the walk be easy and the day be long.",
        "Small notes today make a clear story later.",
        "Breathe out the old week. Welcome the next.",
        "Nothing to prove today. Just walk and check in.",
    )

    val lines: Map<DayKind, List<String>> =
        mapOf(DayKind.A to a, DayKind.B to b, DayKind.WALK to walk, DayKind.SUNDAY to sunday)

    /**
     * The line for a day. [used] holds every written line shown before (repeats included), so a line
     * comes back only after all the lines for that kind of day were shown.
     */
    fun pick(kind: DayKind, facts: Facts, used: List<String>, lastLine: String?): String =
        fromProgress(kind, facts)?.takeIf { it != lastLine } ?: written(kind, facts.date, used)

    fun written(kind: DayKind, date: LocalDate, used: List<String>): String {
        val all = lines.getValue(kind)
        val counts = used.groupingBy { it }.eachCount()
        val fewest = all.minOf { counts[it] ?: 0 }
        val open = all.filter { (counts[it] ?: 0) == fewest }
        return open[Math.floorMod(date.toEpochDay() * 31 + 7, open.size.toLong()).toInt()]
    }

    fun fromProgress(kind: DayKind, f: Facts): String? {
        if (f.missedYesterday) return "Missed yesterday? Today still counts."
        return when (f.date.dayOfWeek) {
            DayOfWeek.MONDAY -> f.workoutsLastWeek.takeIf { it > 0 }?.let { "You did ${count(it, "workout")} last week." }
            DayOfWeek.TUESDAY -> f.walksLastWeek.takeIf { it > 0 }?.let { "You finished ${count(it, "walk")} last week. Here is the next." }
            DayOfWeek.FRIDAY, DayOfWeek.SATURDAY -> f.improved?.takeIf { kind.workout }?.let { "${it.first}: ${it.second}. Well earned." }
            DayOfWeek.SUNDAY -> f.workoutsTotal.takeIf { it > 0 }?.let {
                // Every fourth Sunday, so that the written lines are seen too.
                if ((f.date.toEpochDay() / 7) % 4 == 0L) "${count(it, "workout")} done since you started.".replaceFirstChar(Char::uppercase) else null
            }
            else -> null
        }
    }

    private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
}
