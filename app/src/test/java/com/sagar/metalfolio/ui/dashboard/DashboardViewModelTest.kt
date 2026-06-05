package com.sagar.metalfolio.ui.dashboard

import com.sagar.metalfolio.MainDispatcherRule
import com.sagar.metalfolio.data.FakeFetchMetaDao
import com.sagar.metalfolio.data.FakePriceDao
import com.sagar.metalfolio.data.FakePriceProvider
import com.sagar.metalfolio.data.FakeTimeProvider
import com.sagar.metalfolio.data.FakeTransactionDao
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.data.db.FetchMetaEntity
import com.sagar.metalfolio.data.price.FetchedPrices
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.GoldPurity
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.PriceSource
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = 1_780_000_000_000L

    private val txDao = FakeTransactionDao()
    private val priceDao = FakePriceDao()
    private val metaDao = FakeFetchMetaDao()
    private val provider = FakePriceProvider(Result.success(FetchedPrices(emptyMap(), now)))
    private val clock = FakeTimeProvider(now)

    private val repository = PortfolioRepository(
        transactionDao = txDao,
        priceDao = priceDao,
        fetchMetaDao = metaDao,
        priceProvider = provider,
        timeProvider = clock,
    )

    /** Marks the price cache fresh so the VM's init auto-fetch stays quiet. */
    private suspend fun freshCache() {
        metaDao.upsert(
            FetchMetaEntity(lastAttemptMillis = now, lastSuccessMillis = now, lastError = null),
        )
    }

    private fun buy(metal: Metal, purity: GoldPurity?, qty: Double, amount: Double) =
        Transaction(0, metal, purity, TxType.BUY, qty, amount, LocalDate.parse("2026-01-10"))

    private fun sell(metal: Metal, purity: GoldPurity?, qty: Double, amount: Double) =
        Transaction(0, metal, purity, TxType.SELL, qty, amount, LocalDate.parse("2026-03-10"))

    // ----- snapshot mapping ------------------------------------------------

    @Test
    fun `empty portfolio - zero totals, no fetch when cache fresh`() = runTest {
        freshCache()
        val vm = DashboardViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.loading)
        assertEquals(0.0, state.snapshot.totalCurrentValue, 0.0)
        assertEquals(0.0, state.snapshot.netInvested, 0.0)
        assertEquals(0.0, state.snapshot.overallPl!!, 0.0)
        assertFalse(state.snapshot.hasMissingPrices)
        assertEquals(0, provider.callCount)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `worked example with a sell - hero is total economic pl, not sum of unrealized`() = runTest {
        freshCache()
        // Buy 10 g 22K for 70,000 (avg 7,000), sell 5 g for 40,000, price 7,500/g:
        // realized = 40,000 - 5*7,000 = 5,000; unrealized = 5*(7,500-7,000) = 2,500
        // netInvested = 30,000; value = 37,500; overall = 7,500 = realized + unrealized
        repository.saveTransaction(buy(Metal.GOLD, GoldPurity.K22, 10.0, 70_000.0))
        repository.saveTransaction(sell(Metal.GOLD, GoldPurity.K22, 5.0, 40_000.0))
        repository.setManualPrice(Bucket.GOLD_K22, 7_500.0)

        val vm = DashboardViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val snap = vm.uiState.value.snapshot
        val holding = snap.holdings.single()
        assertEquals(5.0, holding.netQuantity, 1e-9)
        assertEquals(7_000.0, holding.avgCostPerUnit!!, 1e-9)
        assertEquals(37_500.0, holding.currentValue!!, 1e-9)
        assertEquals(2_500.0, holding.unrealizedPl!!, 1e-9)
        assertEquals(5_000.0, holding.realizedPl!!, 1e-9)
        assertEquals(30_000.0, snap.netInvested, 1e-9)
        assertEquals(37_500.0, snap.totalCurrentValue, 1e-9)
        // Hero P/L (7,500) deliberately != the bucket's unrealized column (2,500).
        assertEquals(7_500.0, snap.overallPl!!, 1e-9)
        assertEquals(25.0, snap.overallPlPercent!!, 1e-9)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `held bucket without a price - flagged partial, overall pl null`() = runTest {
        freshCache()
        repository.saveTransaction(buy(Metal.SILVER, null, 100.0, 20_000.0))

        val vm = DashboardViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val snap = vm.uiState.value.snapshot
        assertTrue(snap.hasMissingPrices)
        assertNull(snap.overallPl)
        assertEquals(0.0, snap.totalCurrentValue, 0.0)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    // ----- auto refresh on open --------------------------------------------

    @Test
    fun `init auto-fetches when cache is stale and stores api prices`() = runTest {
        provider.nextResult = Result.success(
            FetchedPrices(mapOf(Bucket.GOLD_K24 to 13_000.0), asOfMillis = now - 1_000),
        )

        val vm = DashboardViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(1, provider.callCount)
        val price = vm.uiState.value.prices.getValue(Bucket.GOLD_K24)
        assertEquals(13_000.0, price.pricePerUnit, 0.0)
        assertEquals(PriceSource.API, price.source)
        assertEquals(now, vm.uiState.value.lastSuccessMillis)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    // ----- manual refresh ---------------------------------------------------

    @Test
    fun `manual refresh success - prices update and message emitted`() = runTest {
        freshCache()
        clock.now = now + 2 * 60 * 60 * 1000 // past the 60-min attempt floor
        provider.nextResult = Result.success(
            FetchedPrices(mapOf(Bucket.SILVER to 210.0), asOfMillis = clock.now),
        )

        val vm = DashboardViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        vm.manualRefresh()
        advanceUntilIdle()

        assertEquals(1, provider.callCount)
        assertEquals(210.0, vm.uiState.value.prices.getValue(Bucket.SILVER).pricePerUnit, 0.0)
        assertEquals("Prices updated", vm.userMessage.value)
        assertFalse(vm.uiState.value.refreshing)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `manual refresh within the hour - throttled, no second call`() = runTest {
        // Stale cache: init fetch runs and stamps lastAttempt = now.
        val vm = DashboardViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(1, provider.callCount)

        vm.manualRefresh()
        advanceUntilIdle()

        assertEquals(1, provider.callCount) // floor held - quota protected
        assertTrue(vm.userMessage.value!!.contains("hour"))
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `manual refresh failure - reason reaches message and state`() = runTest {
        freshCache()
        clock.now = now + 2 * 60 * 60 * 1000
        provider.nextResult = Result.failure(IllegalStateException("api down"))

        val vm = DashboardViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        vm.manualRefresh()
        advanceUntilIdle()

        assertTrue(vm.userMessage.value!!.contains("api down"))
        assertEquals("api down", vm.uiState.value.lastError)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `clearMessage resets the one-shot message`() = runTest {
        freshCache()
        clock.now = now + 2 * 60 * 60 * 1000
        provider.nextResult = Result.success(FetchedPrices(mapOf(Bucket.SILVER to 210.0), clock.now))

        val vm = DashboardViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        vm.manualRefresh()
        advanceUntilIdle()
        vm.clearMessage()

        assertNull(vm.userMessage.value)
        job.cancel()
        coroutineContext.cancelChildren()
    }
}
