package com.sagar.metalfolio.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.sagar.metalfolio.domain.model.Bucket
import kotlinx.coroutines.flow.Flow

/**
 * Cached price state of one bucket - at most 5 rows.
 *
 * API fields and the manual override live side by side so an API refresh can
 * never clobber a user's override and clearing an override falls straight
 * back to the cached API price. DIAMOND only ever has manual fields.
 */
@Entity(tableName = "prices")
data class PriceEntity(
    @PrimaryKey val bucket: Bucket,
    val apiPriceInr: Double?,
    val apiAsOfMillis: Long?,
    val manualPriceInr: Double?,
    val manualSetAtMillis: Long?,
) {
    /** Manual override, while set, always wins. */
    val effectivePriceInr: Double? get() = manualPriceInr ?: apiPriceInr
}

@Dao
interface PriceDao {
    @Upsert
    suspend fun upsert(entity: PriceEntity)

    @Upsert
    suspend fun upsertAll(entities: List<PriceEntity>)

    @Query("SELECT * FROM prices WHERE bucket = :bucket")
    suspend fun getByBucket(bucket: Bucket): PriceEntity?

    @Query("SELECT * FROM prices")
    suspend fun getAll(): List<PriceEntity>

    @Query("SELECT * FROM prices")
    fun observeAll(): Flow<List<PriceEntity>>
}
