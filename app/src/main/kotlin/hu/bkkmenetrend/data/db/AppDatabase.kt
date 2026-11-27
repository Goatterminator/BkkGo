package hu.bkkmenetrend.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorite_stops")
data class FavoriteStop(
    @PrimaryKey val key: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    /** A csoport megállóinak GTFS azonosítói vesszővel elválasztva (adatfrissítés utáni párosításhoz). */
    val stopIds: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "favorite_routes")
data class FavoriteRoute(
    @PrimaryKey val routeId: String,
    val shortName: String,
    val description: String,
    val color: Int,
    val textColor: Int,
    val mode: String,
    val addedAt: Long = System.currentTimeMillis(),
)

/** Elmentett vagy gyakran használt útvonal (honnan–hová). */
@Entity(tableName = "journeys", indices = [Index(value = ["fromName", "toName"], unique = true)])
data class SavedJourney(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromName: String, val fromLat: Double, val fromLon: Double, val fromKey: String?,
    val toName: String, val toLat: Double, val toLon: Double, val toKey: String?,
    val favorite: Boolean = false,
    val useCount: Int = 1,
    val lastUsed: Long = System.currentTimeMillis(),
)

@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey val id: String,
    val title: String,
    val text: String,
    /** Az értesítés időpontja (epoch millis). */
    val fireAt: Long,
    /** A figyelt járatok (változásfigyeléshez), vesszővel. */
    val tripIds: String,
    val routeIds: String,
)

/** Begyűjtött megálló (Megállógyűjtő játék). */
@Entity(tableName = "collected_stops")
data class CollectedStop(
    @PrimaryKey val key: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    /** Közlekedési módok nevei vesszővel (pl. METRO,TRAM). */
    val modes: String,
    val routeIds: String,
    val firstAt: Long,
    val lastAt: Long,
    val visits: Int,
)

/** Játékstatisztika (legjobb pontszám, játszmák, tökéletes megállások). */
@Entity(tableName = "game_stats")
data class GameStat(
    @PrimaryKey val game: String,
    val best: Int,
    val plays: Int,
    val perfects: Int,
    val lastPlayed: Long,
)

@Dao
interface GameDao {
    @Query("SELECT * FROM collected_stops ORDER BY lastAt DESC") fun collected(): Flow<List<CollectedStop>>
    @Query("SELECT * FROM collected_stops WHERE `key` = :key") suspend fun collectedByKey(key: String): CollectedStop?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putCollected(c: CollectedStop)
    @Query("SELECT * FROM game_stats") fun stats(): Flow<List<GameStat>>
    @Query("SELECT * FROM game_stats WHERE game = :game") suspend fun stat(game: String): GameStat?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putStat(s: GameStat)
}

@Dao
interface FavoritesDao {
    @Query("SELECT * FROM favorite_stops ORDER BY addedAt") fun stops(): Flow<List<FavoriteStop>>
    @Query("SELECT * FROM favorite_stops") suspend fun stopsNow(): List<FavoriteStop>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addStop(s: FavoriteStop)
    @Query("DELETE FROM favorite_stops WHERE `key` = :key") suspend fun removeStop(key: String)

    @Query("SELECT * FROM favorite_routes ORDER BY addedAt") fun routes(): Flow<List<FavoriteRoute>>
    @Query("SELECT * FROM favorite_routes") suspend fun routesNow(): List<FavoriteRoute>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addRoute(r: FavoriteRoute)
    @Query("DELETE FROM favorite_routes WHERE routeId = :id") suspend fun removeRoute(id: String)

    @Query("SELECT * FROM journeys ORDER BY favorite DESC, useCount DESC, lastUsed DESC LIMIT 20") fun journeys(): Flow<List<SavedJourney>>
    @Query("SELECT * FROM journeys WHERE fromName = :from AND toName = :to LIMIT 1") suspend fun findJourney(from: String, to: String): SavedJourney?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putJourney(j: SavedJourney)
    @Query("DELETE FROM journeys WHERE id = :id") suspend fun removeJourney(id: Long)

    @Query("SELECT * FROM reminders ORDER BY fireAt") fun reminders(): Flow<List<Reminder>>
    @Query("SELECT * FROM reminders WHERE fireAt > :now") suspend fun activeReminders(now: Long): List<Reminder>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun addReminder(r: Reminder)
    @Query("DELETE FROM reminders WHERE id = :id") suspend fun removeReminder(id: String)
    @Query("DELETE FROM reminders WHERE fireAt < :before") suspend fun purgeReminders(before: Long)
}

@Database(
    entities = [FavoriteStop::class, FavoriteRoute::class, SavedJourney::class, Reminder::class, CollectedStop::class, GameStat::class],
    version = 2, exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favorites(): FavoritesDao
    abstract fun games(): GameDao

    companion object {
        /** 1 → 2: játék táblák; a kedvencek megmaradnak. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `collected_stops` (`key` TEXT NOT NULL, `name` TEXT NOT NULL, `lat` REAL NOT NULL, `lon` REAL NOT NULL, `modes` TEXT NOT NULL, `routeIds` TEXT NOT NULL, `firstAt` INTEGER NOT NULL, `lastAt` INTEGER NOT NULL, `visits` INTEGER NOT NULL, PRIMARY KEY(`key`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `game_stats` (`game` TEXT NOT NULL, `best` INTEGER NOT NULL, `plays` INTEGER NOT NULL, `perfects` INTEGER NOT NULL, `lastPlayed` INTEGER NOT NULL, PRIMARY KEY(`game`))")
            }
        }

        fun create(context: Context) = Room.databaseBuilder(context, AppDatabase::class.java, "bkk.db")
            .addMigrations(MIGRATION_1_2)
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }
}
