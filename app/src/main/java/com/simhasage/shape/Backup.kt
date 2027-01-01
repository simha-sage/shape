package com.simhasage.shape

import org.json.JSONArray
import org.json.JSONObject

/** The backup file: plain JSON with every row of the database. */
object Backup {
    private const val APP = "shape"
    private const val VERSION = 1

    /** Settings that belong to this moment or this phone, not to the backup. */
    private val notSaved = setOf(Keys.TIMER, Keys.ONBOARDED)

    data class Data(
        val sessions: List<Session>,
        val sets: List<SetEntry>,
        val ticks: List<Tick>,
        val bodyChecks: List<BodyCheck>,
        val lines: List<DayLine>,
        val settings: List<Setting>,
    )

    fun write(d: Data): String = JSONObject()
        .put("app", APP)
        .put("version", VERSION)
        .put("sessions", array(d.sessions) { put("day", it.day).put("kind", it.kind).put("startedAt", it.startedAt).putOpt("finishedAt", it.finishedAt) })
        .put("sets", array(d.sets) {
            put("day", it.day).put("moveId", it.moveId).put("setIndex", it.setIndex).put("done", it.done)
            putOpt("kg", it.kg).putOpt("band", it.band).putOpt("reps", it.reps).putOpt("seconds", it.seconds).putOpt("doneAt", it.doneAt)
        })
        .put("ticks", array(d.ticks) { put("day", it.day).put("item", it.item) })
        .put("bodyChecks", array(d.bodyChecks) { put("day", it.day).putOpt("weightKg", it.weightKg).putOpt("waistCm", it.waistCm) })
        .put("lines", array(d.lines) { put("day", it.day).put("text", it.text) })
        .put("settings", array(d.settings.filter { it.name !in notSaved }) { put("name", it.name).put("value", it.value) })
        .toString(1)

    /** Throws if the text is not a whole Shape backup. Nothing is saved here. */
    fun read(text: String): Data {
        val o = JSONObject(text)
        require(o.getString("app") == APP) { "Not a Shape backup" }
        require(o.getInt("version") <= VERSION) { "Made by a newer app" }
        return Data(
            o.list("sessions") { Session(getLong("day"), DayKind.valueOf(getString("kind")).name, getLong("startedAt"), longOrNull("finishedAt")) },
            o.list("sets") {
                SetEntry(
                    getLong("day"), getString("moveId"), getInt("setIndex"), doubleOrNull("kg"),
                    if (has("band")) getString("band") else null, longOrNull("reps")?.toInt(), longOrNull("seconds")?.toInt(),
                    getBoolean("done"), longOrNull("doneAt"),
                )
            },
            o.list("ticks") { Tick(getLong("day"), getString("item")) },
            o.list("bodyChecks") { BodyCheck(getLong("day"), doubleOrNull("weightKg"), doubleOrNull("waistCm")) },
            o.list("lines") { DayLine(getLong("day"), getString("text")) },
            o.list("settings") { Setting(getString("name"), getString("value")) }.filter { it.name !in notSaved },
        )
    }

    private fun <T> array(items: List<T>, fill: JSONObject.(T) -> Unit) =
        JSONArray().also { a -> items.forEach { x -> a.put(JSONObject().apply { fill(x) }) } }

    private fun <T> JSONObject.list(name: String, make: JSONObject.() -> T): List<T> =
        getJSONArray(name).let { a -> List(a.length()) { a.getJSONObject(it).make() } }

    private fun JSONObject.longOrNull(n: String) = if (has(n)) getLong(n) else null
    private fun JSONObject.doubleOrNull(n: String) = if (has(n)) getDouble(n) else null
}
