package com.kbk.launcher.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/** A locked app opened after the breathing or with an emergency unlock (C-04, C-06). */
@Entity(tableName = "unlocks")
data class UnlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val atMs: Long,
    val untilMs: Long,
    val minutes: Int,
    /** One unlock of several apps shares one [atMs], so it counts once. */
    @ColumnInfo(defaultValue = "0") val emergency: Boolean = false,
)

data class PackageTime(val packageName: String, val atMs: Long)

@Dao
interface LockDao {
    @Insert suspend fun insertUnlock(unlock: UnlockEntity)

    @Query("SELECT packageName, MAX(untilMs) AS atMs FROM unlocks WHERE untilMs > :nowMs GROUP BY packageName")
    suspend fun activeUnlocks(nowMs: Long): List<PackageTime>

    @Query("UPDATE unlocks SET untilMs = :nowMs WHERE packageName = :packageName AND untilMs > :nowMs")
    suspend fun endUnlocks(packageName: String, nowMs: Long)

    @Query("UPDATE unlocks SET untilMs = :nowMs WHERE untilMs > :nowMs")
    suspend fun endAllUnlocks(nowMs: Long)

    @Query("SELECT COUNT(DISTINCT atMs) FROM unlocks WHERE emergency = 1 AND atMs >= :sinceMs")
    suspend fun emergencyUsedSince(sinceMs: Long): Int

    @Query("SELECT COUNT(DISTINCT atMs) FROM unlocks WHERE atMs >= :sinceMs")
    suspend fun unlocksSince(sinceMs: Long): Int
}

@Database(entities = [UnlockEntity::class], version = 1, exportSchema = true)
abstract class LockDatabase : RoomDatabase() {
    abstract fun dao(): LockDao

    companion object {
        fun create(context: Context): LockDatabase = Room.databaseBuilder(context, LockDatabase::class.java, "launcher.db").build()
    }
}
