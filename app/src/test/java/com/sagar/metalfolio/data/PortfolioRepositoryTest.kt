package com.sagar.metalfolio.data

import com.sagar.metalfolio.data.db.FetchMetaEntity
import com.sagar.metalfolio.data.db.PriceEntity
import com.sagar.metalfolio.data.price.FetchedPrices
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.GoldPurity
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.PriceSource
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioRepositoryTest {

    private companion object {
        const val T0 = 1_750_000_000_000L
        const val HOUR = 60L * 60 * 1000
        const val DAY = 24 * HOUR
    }

    private val time = FakeTimeProvider(now = T0)
    private val txDao = FakeTransactionDao()
    private val priceDao = FakePriceDao()
    private val metaDao = FakeFetchMetaDao()

    private fun goodFetch(asOf: Long = T0) = Result.success(
        FetchedPrices(
            pricesInrPerUnit = mapOf(
                Bucket.GOLD_K24 to 6800.0,
                Bucket.GOLD_K22 to 6230.0,
                Bucket.GOLD_K18 to 5100.0,
                Bucket.SILVER to 95.0,
            ),
            asOfMillis = asOf,
        ),
    )

    private fun repo(provider: FakePriceProvider) =
        PortfolioRepository(txDao, priceDao, metaDao, provider, time)

    // ----- transactions: domain <-> entity mapping ----------------------

    @Test
    fun `save then observe round-trips a transaction through the entity mapping`() = runTest {
        val provider = FakePriceProvider(goodFetch())
        val r = repo(provider)
        val tx = Transaction(
            id = 0,
            metal = Metal.GOLD,
            purity = GoldPurity.K22,
            type = TxType.BUY,
            quantity = 12.5,
            amountInr = 77812.5,
            date = LocalDate.parse("2026-03-01"),
            note = "anniversary coin",
        )

        r.saveTransaction(tx)

        val stored = r.observeTransactions().first().single()
        assertEquals(tx.copy(id = stored.id), stored)
        assertTrue(stored.id > 0)
    }

    @Test
    fun `saving with an existing id updates instead of inserting`() = runTest {
        val r = repo(FakePriceProvider(goodFetch()))
        r.saveTransaction(buy(qty = 10.0, amount = 60000.0))
        val original = r.observeTransactions().first().single()

        r.saveTransaction(original.copy(quantity = 11.0, amountInr = 66000.0))

        val all = r.observeTransactions().first()
        assertEquals(1, all.size)
        assertEquals(11.0, all.single().quantity, 1e-9)
    }

    @Test
    fun `delete removes the row`() = runTest {
        val r = repo(FakePriceProvider(goodFetch()))
        r.saveTransaction(buy(qty = 10.0, amount = 60000.0))
        val id = r.observeTransactions().first().single().id

        r.deleteTransaction(id)

        assertTrue(r.observeTransactions().first().isEmpty())
    }

    // ----- refresh policy ------------------------------------------------

    @Test
    fun `first launch (no meta) - refreshIfStale fetches and stores prices`() = runTest {
        val provider = FakePriceProvider(goodFetch())
        val result = repo(provider).refreshIfStale()

        assertEquals(RefreshResult.Success, result)
        assertEquals(1, provider.callCount)
        assertEquals(6800.0, priceDao.getByBucket(Bucket.GOLD_K24)!!.apiPriceInr!!, 1e-9)
        val meta = metaDao.get()!!
        assertEquals(T0, meta.lastSuccessMillis)
        assertEquals(T0, meta.lastAttemptMillis)
        assertNull(meta.lastError)
    }

    @Test
    fun `fresh cache - refreshIfStale skips without calling the provider`() = runTest {
        metaDao.upsert(FetchMetaEntity(lastAttemptMillis = T0 - 2 * HOUR, lastSuccessMillis = T0 - 2 * HOUR, lastError = null))
        val provider = FakePriceProvider(goodFetch())

        val result = repo(provider).refreshIfStale()

        assertEquals(RefreshResult.Skipped, result)
        assertEquals(0, provider.callCount)
    }

    @Test
    fun `stale cache - refreshIfStale fetches and preserves the manual override`() = runTest {
        metaDao.upsert(FetchMetaEntity(lastAttemptMillis = T0 - 2 * DAY, lastSuccessMillis = T0 - 2 * DAY, lastError = null))
        priceDao.upsert(
            PriceEntity(
                bucket = Bucket.GOLD_K24,
                apiPriceInr = 6000.0,
                apiAsOfMillis = T0 - 2 * DAY,
                manualPriceInr = 6500.0,
                manualSetAtMillis = T0 - DAY,
            ),
        )
        val provider = FakePriceProvider(goodFetch(asOf = T0 - 1000))

        val result = repo(provider).refreshIfStale()

        assertEquals(RefreshResult.Success, result)
        val row = priceDao.getByBucket(Bucket.GOLD_K24)!!
        assertEquals(6800.0, row.apiPriceInr!!, 1e-9)       // refreshed
        assertEquals(T0 - 1000, row.apiAsOfMillis)           // provider timestamp
        assertEquals(6500.0, row.manualPriceInr!!, 1e-9)     // untouched
        assertEquals(T0 - DAY, row.manualSetAtMillis)
    }

    @Test
    fun `stale cache but recent failed attempt - refreshIfStale backs off`() = runTest {
        metaDao.upsert(
            FetchMetaEntity(
                lastAttemptMillis = T0 - 10 * 60 * 1000, // attempted 10 min ago
                lastSuccessMillis = T0 - 3 * DAY,        // stale
                lastError = "HTTP 429",
            ),
        )
        val provider = FakePriceProvider(goodFetch())

        val result = repo(provider).refreshIfStale()

        assertEquals(RefreshResult.Skipped, result)
        assertEquals(0, provider.callCount)
    }

    @Test
    fun `provider failure - cached prices stay, error and attempt recorded`() = runTest {
        priceDao.upsert(
            PriceEntity(Bucket.GOLD_K24, apiPriceInr = 6000.0, apiAsOfMillis = T0 - 2 * DAY, manualPriceInr = null, manualSetAtMillis = null),
        )
        metaDao.upsert(FetchMetaEntity(lastAttemptMillis = T0 - 2 * DAY, lastSuccessMillis = T0 - 2 * DAY, lastError = null))
        val provider = FakePriceProvider(Result.failure(RuntimeException("rate limited")))

        val result = repo(provider).refreshIfStale()

        assertTrue(result is RefreshResult.Failed)
        assertEquals(6000.0, priceDao.getByBucket(Bucket.GOLD_K24)!!.apiPriceInr!!, 1e-9)
        val meta = metaDao.get()!!
        assertEquals(T0, meta.lastAttemptMillis)            // attempt recorded
        assertEquals(T0 - 2 * DAY, meta.lastSuccessMillis)  // success unchanged
        assertEquals("rate limited", meta.lastError)
    }

    @Test
    fun `manual refresh within the floor is throttled`() = runTest {
        metaDao.upsert(FetchMetaEntity(lastAttemptMillis = T0 - 30 * 60 * 1000, lastSuccessMillis = T0 - 30 * 60 * 1000, lastError = null))
        val provider = FakePriceProvider(goodFetch())

        val result = repo(provider).manualRefresh()

        assertEquals(RefreshResult.Throttled, result)
        assertEquals(0, provider.callCount)
    }

    @Test
    fun `manual refresh after the floor fetches even when cache is not 24h-stale`() = runTest {
        metaDao.upsert(FetchMetaEntity(lastAttemptMillis = T0 - 2 * HOUR, lastSuccessMillis = T0 - 2 * HOUR, lastError = null))
        val provider = FakePriceProvider(goodFetch())

        val result = repo(provider).manualRefresh()

        assertEquals(RefreshResult.Success, result)
        assertEquals(1, provider.callCount)
    }

    // ----- manual overrides ----------------------------------------------

    @Test
    fun `setManualPrice creates the row when none exists (diamond)`() = runTest {
        val r = repo(FakePriceProvider(goodFetch()))

        r.setManualPrice(Bucket.DIAMOND, 120000.0)

        val row = priceDao.getByBucket(Bucket.DIAMOND)!!
        assertEquals(120000.0, row.manualPriceInr!!, 1e-9)
        assertEquals(T0, row.manualSetAtMillis)
        assertNull(row.apiPriceInr)
    }

    @Test
    fun `clearManualPrice keeps the cached API price`() = runTest {
        priceDao.upsert(
            PriceEntity(Bucket.SILVER, apiPriceInr = 90.0, apiAsOfMillis = T0 - DAY, manualPriceInr = 95.0, manualSetAtMillis = T0 - DAY),
        )
        val r = repo(FakePriceProvider(goodFetch()))

        r.clearManualPrice(Bucket.SILVER)

        val row = priceDao.getByBucket(Bucket.SILVER)!!
        assertNull(row.manualPriceInr)
        assertNull(row.manualSetAtMillis)
        assertEquals(90.0, row.apiPriceInr!!, 1e-9)
    }

    @Test
    fun `observePrices - manual wins, API used otherwise, unpriced buckets absent`() = runTest {
        priceDao.upsertAll(
            listOf(
                PriceEntity(Bucket.GOLD_K24, apiPriceInr = 6800.0, apiAsOfMillis = T0, manualPriceInr = null, manualSetAtMillis = null),
                PriceEntity(Bucket.SILVER, apiPriceInr = 90.0, apiAsOfMillis = T0, manualPriceInr = 95.0, manualSetAtMillis = T0 - HOUR),
                PriceEntity(Bucket.DIAMOND, apiPriceInr = null, apiAsOfMillis = null, manualPriceInr = null, manualSetAtMillis = null),
            ),
        )
        val r = repo(FakePriceProvider(goodFetch()))

        val prices = r.observePrices().first()

        assertEquals(PriceSource.API, prices[Bucket.GOLD_K24]!!.source)
        assertEquals(6800.0, prices[Bucket.GOLD_K24]!!.pricePerUnit, 1e-9)
        assertEquals(PriceSource.MANUAL, prices[Bucket.SILVER]!!.source)
        assertEquals(95.0, prices[Bucket.SILVER]!!.pricePerUnit, 1e-9)
        assertEquals(T0 - HOUR, prices[Bucket.SILVER]!!.asOfMillis)
        assertFalse(Bucket.DIAMOND in prices) // no price at all -> absent
        assertFalse(Bucket.GOLD_K22 in prices)
    }

    private fun buy(qty: Double, amount: Double) = Transaction(
        id = 0,
        metal = Metal.GOLD,
        purity = GoldPurity.K24,
        type = TxType.BUY,
        quantity = qty,
        amountInr = amount,
        date = LocalDate.parse("2026-01-15"),
    )
}
