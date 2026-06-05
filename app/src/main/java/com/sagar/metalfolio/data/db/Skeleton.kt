package com.sagar.metalfolio.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

/*
 * Phase 0 walking-skeleton schema. Its only job is to prove that the
 * Room + KSP toolchain compiles. Replaced by the real schema
 * (transactions / prices / fetch_meta) in Phase 1.
 */

@Entity(tableName = "skeleton")
data class SkeletonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
)

@Dao
interface SkeletonDao {
    @Insert
    suspend fun insert(entity: SkeletonEntity): Long

    @Query("SELECT COUNT(*) FROM skeleton")
    suspend fun count(): Long
}

@Database(entities = [SkeletonEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun skeletonDao(): SkeletonDao
}
