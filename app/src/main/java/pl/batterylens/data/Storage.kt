package pl.batterylens.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
data class Sample(
    @PrimaryKey val time: Long, val level: Int?, val ma: Double?, val average: Double?,
    val mv: Int?, val temp: Double?, val charge: Long?, val cycles: Int?, val charging: Boolean,
    val screen: Boolean, val idle: Boolean, val thermal: Int, val saver: Boolean, val foreground: String?
) {
    val mw: Double? get() = ma?.let { current -> mv?.let { current * it / 1000 } }
}
@Entity
data class Change(@PrimaryKey(autoGenerate=true) val id: Long=0, val time: Long,
    val kind: String, val target: String, val previous: String?, val value: String, val state: String)

@Dao
interface Ledger {
    @Insert suspend fun add(sample: Sample)
    @Insert suspend fun log(change: Change): Long
    @Query("UPDATE Change SET state=:state WHERE id=:id") suspend fun mark(id: Long,state: String)
    @Query("SELECT * FROM Change ORDER BY id DESC") fun changes(): Flow<List<Change>>
    @Query("SELECT * FROM Change WHERE id IN (:ids) ORDER BY id DESC") suspend fun byIds(ids: List<Long>): List<Change>
    @Query("SELECT * FROM Sample ORDER BY time DESC LIMIT 1") fun latest(): Flow<Sample?>
    @Query("SELECT * FROM Sample WHERE time>=:since ORDER BY time") suspend fun history(since: Long): List<Sample>
    @Query("DELETE FROM Sample WHERE time<:before") suspend fun prune(before: Long)
}
/** Wywołanie polecenia uprzywilejowanego (przez Shizuku): do audytu w Dzienniku. */
@Entity(indices=[Index("time")])
data class CommandLog(@PrimaryKey(autoGenerate=true) val id: Long=0, val time: Long, val command: String,
    val code: Int?, val durationMs: Long, val error: String?)

/** Dzienny punkt kondycji baterii: szacowana pojemność z ładunku i poziomu. */
@Entity
data class HealthPoint(@PrimaryKey val day: Long, val capacityMah: Double, val samples: Int, val cycles: Int?)

@Dao
interface Audit {
    @Insert suspend fun add(entry: CommandLog)
    @Query("SELECT * FROM CommandLog ORDER BY id DESC LIMIT :limit") fun recent(limit: Int): Flow<List<CommandLog>>
    @Query("DELETE FROM CommandLog WHERE time<:before") suspend fun prune(before: Long)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun health(point: HealthPoint)
    @Query("SELECT * FROM HealthPoint ORDER BY day") suspend fun healthHistory(): List<HealthPoint>
}

@Database(entities=[Sample::class,Change::class,Counter::class,CommandLog::class,HealthPoint::class], version=3, exportSchema=true)
abstract class LensDb : RoomDatabase() { abstract fun counters(): CounterDao; abstract fun ledger(): Ledger; abstract fun audit(): Audit }

