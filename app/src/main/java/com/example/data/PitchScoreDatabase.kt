package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "active_innings")
data class ActiveInningsEntity(
    @PrimaryKey val id: Int = 1,
    val matchTitle: String,
    val targetRuns: Int?,
    val totalOversLimit: Int?,
    val eventsSerialized: String,
    val keepScreenOn: Boolean,
    val isDarkMode: Boolean = false,
    val wideAddsExtra: Boolean = true,
    val noBallAddsExtra: Boolean = true,
    val trackPlayers: Boolean = false,
    val battingTeam: String = "A",
    val teamAName: String = "Team A",
    val teamBName: String = "Team B",
    val teamAMaxPlayers: Int = 7,
    val teamBMaxPlayers: Int = 7,
    val strikerName: String = "",
    val nonStrikerName: String = "",
    val bowlerName: String = "",
    val inningsNumber: Int = 1,
    val firstInningsJson: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "players")
data class PlayerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val team: String, // "A" or "B"
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_matches")
data class SavedMatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val totalRuns: Int,
    val wickets: Int,
    val legalBalls: Int,
    val oversFormatted: String,
    val runRate: String,
    val targetRuns: Int?,
    val totalOversLimit: Int?,
    val fours: Int,
    val sixes: Int,
    val wides: Int,
    val noBalls: Int,
    val resultSummary: String,
    val eventsSerialized: String,
    val battingTeamName: String = "Team A",
    val bowlingTeamName: String = "Team B",
    val scorecardJson: String = "",
    val hasTwoInnings: Boolean = false,
    val firstInningsJson: String = "",
    val savedAt: Long = System.currentTimeMillis()
)

@Dao
interface ActiveInningsDao {
    @Query("SELECT * FROM active_innings WHERE id = 1 LIMIT 1")
    suspend fun getActiveInnings(): ActiveInningsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveActiveInnings(entity: ActiveInningsEntity)

    @Query("DELETE FROM active_innings")
    suspend fun clearActiveInnings()
}

@Dao
interface PlayerDao {
    @Query("SELECT * FROM players ORDER BY createdAt ASC")
    fun observeAllPlayers(): Flow<List<PlayerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlayer(player: PlayerEntity): Long

    @Query("UPDATE players SET name = :name WHERE id = :id")
    suspend fun renamePlayer(id: Long, name: String)

    @Query("UPDATE players SET team = :newTeam WHERE id = :id")
    suspend fun movePlayerToTeam(id: Long, newTeam: String)

    @Query("DELETE FROM players WHERE id = :id")
    suspend fun deletePlayerById(id: Long)

    @Query("SELECT COUNT(*) FROM players")
    suspend fun countPlayers(): Int
}

@Dao
interface SavedMatchDao {
    @Query("SELECT * FROM saved_matches ORDER BY savedAt DESC")
    fun observeAllMatches(): Flow<List<SavedMatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatch(match: SavedMatchEntity): Long

    @Query("DELETE FROM saved_matches WHERE id = :id")
    suspend fun deleteMatchById(id: Long)
}

@Database(
    entities = [ActiveInningsEntity::class, PlayerEntity::class, SavedMatchEntity::class],
    version = 4,
    exportSchema = false
)
abstract class PitchScoreDatabase : RoomDatabase() {
    abstract fun activeInningsDao(): ActiveInningsDao
    abstract fun playerDao(): PlayerDao
    abstract fun savedMatchDao(): SavedMatchDao

    companion object {
        @Volatile
        private var INSTANCE: PitchScoreDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE active_innings ADD COLUMN isDarkMode INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE active_innings ADD COLUMN wideAddsExtra INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN noBallAddsExtra INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN trackPlayers INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN battingTeam TEXT NOT NULL DEFAULT 'A'")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN teamAName TEXT NOT NULL DEFAULT 'Team A'")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN teamBName TEXT NOT NULL DEFAULT 'Team B'")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN teamAMaxPlayers INTEGER NOT NULL DEFAULT 7")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN teamBMaxPlayers INTEGER NOT NULL DEFAULT 7")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN strikerName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN nonStrikerName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN bowlerName TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE saved_matches ADD COLUMN battingTeamName TEXT NOT NULL DEFAULT 'Team A'")
                db.execSQL("ALTER TABLE saved_matches ADD COLUMN bowlingTeamName TEXT NOT NULL DEFAULT 'Team B'")
                db.execSQL("ALTER TABLE saved_matches ADD COLUMN scorecardJson TEXT NOT NULL DEFAULT ''")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS players (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        team TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE active_innings ADD COLUMN inningsNumber INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE active_innings ADD COLUMN firstInningsJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE saved_matches ADD COLUMN hasTwoInnings INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saved_matches ADD COLUMN firstInningsJson TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): PitchScoreDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PitchScoreDatabase::class.java,
                    "pitchscore_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
