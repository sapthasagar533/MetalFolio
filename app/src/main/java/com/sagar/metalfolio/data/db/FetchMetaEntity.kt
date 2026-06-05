package com.sagar.metalfolio.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Singleton row recording API fetch attempts. Drives the 24h staleness check,
 * the 60-min manual-refresh floor and the "updated X ago" label.
 */
@Entity(tableName = "fetch_meta")
data class FetchMetaEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    /** Last time a fetch was started (success or not). Throttles retries. */
    val lastAttemptMillis: Long?,
    /** Last time prices were successfully stored. Drives staleness. */
    val lastSuccessMillis: Long?,
    /** Human-readable reason of the last failure, null after a success. */
    val lastError: String?,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

@Dao
interface FetchMetaDao {
    @Upsert
    suspend fun upsert(entity: FetchMetaEntity)

    @Query("SELECT * FROM fetch_meta WHERE id = ${FetchMetaEntity.SINGLETON_ID}")
    suspend fun get(): FetchMetaEntity?

    @Query("SELECT * FROM fetch_meta WHERE id = ${FetchMetaEntity.SINGLETON_ID}")
    fun observe(): Flow<FetchMetaEntity?>
}
