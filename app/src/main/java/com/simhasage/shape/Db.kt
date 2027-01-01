package com.simhasage.shape

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Dates are stored as epoch days, times as epoch milliseconds. */
@Entity
data class Session(
    @PrimaryKey val day: Long,
    val kind: String,
    val startedAt: Long,
    val finishedAt: Long? = null,
)

@Entity(primaryKeys = ["day", "moveId", "setIndex"], indices = [Index("moveId")])
data class SetEntry(
    val day: Long,
    val moveId: String,
    val setIndex: Int,
    val kg: Double? = null,
    val band: String? = null,
    val reps: Int? = null,
    val seconds: Int? = null,
    /** False while the numbers were changed but the set is not done yet. */
    val done: Boolean = false,
    val doneAt: Long? = null,
)

/** A posture move or a walk that was ticked. */
@Entity(primaryKeys = ["day", "item"])
data class Tick(val day: Long, val item: String)

@Entity
data class BodyCheck(@PrimaryKey val day: Long, val weightKg: Double?, val waistCm: Double?)

@Entity
data class DayLine(@PrimaryKey val day: Long, val text: String)

@Entity
data class Setting(@PrimaryKey val name: String, val value: String)

@Dao
interface ShapeDao {
    @Query("SELECT * FROM Session") fun sessions(): Flow<List<Session>>
    @Query("SELECT * FROM SetEntry WHERE done = 1 ORDER BY day, setIndex") fun doneSets(): Flow<List<SetEntry>>
    @Query("SELECT * FROM SetEntry WHERE day = :day ORDER BY setIndex") fun setsOn(day: Long): Flow<List<SetEntry>>
    @Query("SELECT * FROM Tick WHERE day = :day") fun ticksOn(day: Long): Flow<List<Tick>>
    @Query("SELECT * FROM BodyCheck ORDER BY day") fun bodyChecks(): Flow<List<BodyCheck>>
    @Query("SELECT * FROM Setting") fun settings(): Flow<List<Setting>>
    @Query("SELECT text FROM DayLine WHERE day = :day") fun line(day: Long): Flow<String?>

    @Query("SELECT * FROM Session") suspend fun allSessions(): List<Session>
    @Query("SELECT * FROM SetEntry ORDER BY day, moveId, setIndex") suspend fun allSets(): List<SetEntry>
    @Query("SELECT * FROM Tick") suspend fun allTicks(): List<Tick>
    @Query("SELECT * FROM BodyCheck ORDER BY day") suspend fun allBodyChecks(): List<BodyCheck>
    @Query("SELECT * FROM DayLine ORDER BY day") suspend fun allLines(): List<DayLine>
    @Query("SELECT * FROM Setting") suspend fun allSettings(): List<Setting>

    @Query("SELECT * FROM Session WHERE day = :day") suspend fun session(day: Long): Session?
    @Query("SELECT * FROM SetEntry WHERE day = :day AND moveId = :move AND setIndex = :index") suspend fun set(day: Long, move: String, index: Int): SetEntry?
    @Query("SELECT * FROM SetEntry WHERE day = :day AND done = 1") suspend fun doneSetsOn(day: Long): List<SetEntry>
    @Query("SELECT value FROM Setting WHERE name = :name") suspend fun setting(name: String): String?

    @Upsert suspend fun put(x: Session)
    @Upsert suspend fun put(x: SetEntry)
    @Upsert suspend fun put(x: Tick)
    @Upsert suspend fun put(x: BodyCheck)
    @Upsert suspend fun put(x: DayLine)
    @Upsert suspend fun put(x: Setting)
    @Query("DELETE FROM Tick WHERE day = :day AND item = :item") suspend fun untick(day: Long, item: String)
    @Query("DELETE FROM Setting WHERE name = :name") suspend fun removeSetting(name: String)

    @Query("DELETE FROM Session") suspend fun clearSessions()
    @Query("DELETE FROM SetEntry") suspend fun clearSets()
    @Query("DELETE FROM Tick") suspend fun clearTicks()
    @Query("DELETE FROM BodyCheck") suspend fun clearBodyChecks()
    @Query("DELETE FROM DayLine") suspend fun clearLines()
    @Query("DELETE FROM Setting") suspend fun clearSettings()

    /** Replaces everything in one step: if any part fails, the old data stays. */
    @Transaction
    suspend fun replaceAll(b: Backup.Data) {
        clearSessions(); clearSets(); clearTicks(); clearBodyChecks(); clearLines(); clearSettings()
        b.sessions.forEach { put(it) }
        b.sets.forEach { put(it) }
        b.ticks.forEach { put(it) }
        b.bodyChecks.forEach { put(it) }
        b.lines.forEach { put(it) }
        b.settings.forEach { put(it) }
    }

    @Transaction
    suspend fun everything() = Backup.Data(allSessions(), allSets(), allTicks(), allBodyChecks(), allLines(), allSettings())
}

@Database(
    entities = [Session::class, SetEntry::class, Tick::class, BodyCheck::class, DayLine::class, Setting::class],
    version = 1,
    exportSchema = true,
)
abstract class ShapeDb : RoomDatabase() {
    abstract fun dao(): ShapeDao

    companion object {
        fun open(context: Context) = Room.databaseBuilder(context, ShapeDb::class.java, "shape.db").build()
    }
}
