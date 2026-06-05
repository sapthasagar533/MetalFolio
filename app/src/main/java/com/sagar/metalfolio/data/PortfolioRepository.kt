package com.sagar.metalfolio.data

import com.sagar.metalfolio.data.db.FetchMetaDao
import com.sagar.metalfolio.data.db.FetchMetaEntity
import com.sagar.metalfolio.data.db.PriceDao
import com.sagar.metalfolio.data.db.PriceEntity
import com.sagar.metalfolio.data.db.TransactionDao
import com.sagar.metalfolio.data.db.toEntity
import com.sagar.metalfolio.data.price.FetchedPrices
import com.sagar.metalfolio.data.price.PriceProvider
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.BucketPrice
import com.sagar.metalfolio.domain.model.PriceSource
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.util.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Outcome of a price-refresh request. */
sealed interface RefreshResult {
    /** Prices fetched and cached. */
    data object Success : RefreshResult

    /** Cache is fresh (or an attempt happened too recently) - no call made. */
    data object Skipped : RefreshResult

    /** Manual refresh blocked by the 60-min floor - no call made. */
    data object Throttled : RefreshResult

    /** Fetch attempted and failed; cached prices remain in force. */
    data class Failed(val message: String) : RefreshResult
}

/**
 * Single facade over Room and the price source.
 *
 * Refresh policy (free tier = 100 requests/month; one refresh = 2 requests):
 * - auto refresh on app open only when the last SUCCESS is older than 24h,
 *   and the last ATTEMPT is older than 60 min (failed attempts also back off)
 * - manual refresh allowed only when the last ATTEMPT is older than 60 min
 */
class PortfolioRepository(
    private val transactionDao: TransactionDao,
    private val priceDao: PriceDao,
    private val fetchMetaDao: FetchMetaDao,
    private val priceProvider: PriceProvider,
    private val timeProvider: TimeProvider,
) {
    companion object {
        const val STALE_AFTER_MILLIS: Long = 24L * 60 * 60 * 1000
        const val ATTEMPT_FLOOR_MILLIS: Long = 60L * 60 * 1000
    }

    // ----- transactions ------------------------------------------------

    fun observeTransactions(): Flow<List<Transaction>> =
        transactionDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun getAllTransactions(): List<Transaction> =
        transactionDao.getAll().map { it.toDomain() }

    suspend fun getTransaction(id: Long): Transaction? =
        transactionDao.getById(id)?.toDomain()

    /** Inserts when [Transaction.id] is 0, updates otherwise. */
    suspend fun saveTransaction(transaction: Transaction) {
        val entity = transaction.toEntity()
        if (entity.id == 0L) transactionDao.insert(entity) else transactionDao.update(entity)
    }

    suspend fun deleteTransaction(id: Long) {
        transactionDao.deleteById(id)
    }

    // ----- prices -------------------------------------------------------

    /** Effective price per bucket (manual override wins); unpriced buckets absent. */
    fun observePrices(): Flow<Map<Bucket, BucketPrice>> =
        priceDao.observeAll().map { rows ->
            rows.mapNotNull { it.toBucketPriceOrNull() }.associateBy { it.bucket }
        }

    fun observeFetchMeta(): Flow<FetchMetaEntity?> = fetchMetaDao.observe()

    suspend fun setManualPrice(bucket: Bucket, pricePerUnit: Double) {
        val existing = priceDao.getByBucket(bucket) ?: emptyRow(bucket)
        priceDao.upsert(
            existing.copy(
                manualPriceInr = pricePerUnit,
                manualSetAtMillis = timeProvider.nowMillis(),
            ),
        )
    }

    suspend fun clearManualPrice(bucket: Bucket) {
        val existing = priceDao.getByBucket(bucket) ?: return
        priceDao.upsert(existing.copy(manualPriceInr = null, manualSetAtMillis = null))
    }

    // ----- refresh policy ------------------------------------------------

    /** Called on app open. Fetches only when the cache is genuinely stale. */
    suspend fun refreshIfStale(): RefreshResult {
        val now = timeProvider.nowMillis()
        val meta = fetchMetaDao.get()
        val lastSuccess = meta?.lastSuccessMillis
        val lastAttempt = meta?.lastAttemptMillis

        val isFresh = lastSuccess != null && now - lastSuccess < STALE_AFTER_MILLIS
        // A recent attempt (even a failed one) backs off, so an unreachable API
        // can't burn quota on every app open.
        val attemptedRecently = lastAttempt != null && now - lastAttempt < ATTEMPT_FLOOR_MILLIS
        if (isFresh || attemptedRecently) return RefreshResult.Skipped

        return doFetch(meta)
    }

    /** User-initiated refresh; floored to protect the API quota. */
    suspend fun manualRefresh(): RefreshResult {
        val now = timeProvider.nowMillis()
        val meta = fetchMetaDao.get()
        val lastAttempt = meta?.lastAttemptMillis
        if (lastAttempt != null && now - lastAttempt < ATTEMPT_FLOOR_MILLIS) {
            return RefreshResult.Throttled
        }
        return doFetch(meta)
    }

    private suspend fun doFetch(previousMeta: FetchMetaEntity?): RefreshResult {
        val now = timeProvider.nowMillis()
        // Record the attempt before the network call: a crash mid-fetch must
        // not lead to an immediate retry storm.
        fetchMetaDao.upsert(
            FetchMetaEntity(
                lastAttemptMillis = now,
                lastSuccessMillis = previousMeta?.lastSuccessMillis,
                lastError = previousMeta?.lastError,
            ),
        )

        return priceProvider.fetchPrices().fold(
            onSuccess = { fetched ->
                storeApiPrices(fetched)
                fetchMetaDao.upsert(
                    FetchMetaEntity(lastAttemptMillis = now, lastSuccessMillis = now, lastError = null),
                )
                RefreshResult.Success
            },
            onFailure = { error ->
                val message = error.message ?: error.javaClass.simpleName
                fetchMetaDao.upsert(
                    FetchMetaEntity(
                        lastAttemptMillis = now,
                        lastSuccessMillis = previousMeta?.lastSuccessMillis,
                        lastError = message,
                    ),
                )
                RefreshResult.Failed(message)
            },
        )
    }

    /** Merge fetched API prices into the rows, never touching manual fields. */
    private suspend fun storeApiPrices(fetched: FetchedPrices) {
        val merged = fetched.pricesInrPerUnit.map { (bucket, price) ->
            val existing = priceDao.getByBucket(bucket) ?: emptyRow(bucket)
            existing.copy(apiPriceInr = price, apiAsOfMillis = fetched.asOfMillis)
        }
        priceDao.upsertAll(merged)
    }

    private fun emptyRow(bucket: Bucket) = PriceEntity(
        bucket = bucket,
        apiPriceInr = null,
        apiAsOfMillis = null,
        manualPriceInr = null,
        manualSetAtMillis = null,
    )

    private fun PriceEntity.toBucketPriceOrNull(): BucketPrice? = when {
        manualPriceInr != null -> BucketPrice(bucket, manualPriceInr, PriceSource.MANUAL, manualSetAtMillis)
        apiPriceInr != null -> BucketPrice(bucket, apiPriceInr, PriceSource.API, apiAsOfMillis)
        else -> null
    }
}
