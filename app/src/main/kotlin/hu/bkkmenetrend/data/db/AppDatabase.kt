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

@Database(entities = [FavoriteStop::class, FavoriteRoute::class, SavedJourney::class, Reminder::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favorites(): FavoritesDao

    companion object {
        fun create(context: Context) = Room.databaseBuilder(context, AppDatabase::class.java, "bkk.db")
            .fallbackToDestructiveMigration()
            .build()
    }
}
