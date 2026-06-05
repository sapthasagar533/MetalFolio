package com.sagar.metalfolio.ui.detail

import com.sagar.metalfolio.MainDispatcherRule
import com.sagar.metalfolio.data.FakeFetchMetaDao
import com.sagar.metalfolio.data.FakePriceDao
import com.sagar.metalfolio.data.FakePriceProvider
import com.sagar.metalfolio.data.FakeTimeProvider
import com.sagar.metalfolio.data.FakeTransactionDao
import com.sagar.metalfolio.data.PortfolioRepository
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
class BucketDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = 1_780_000_000_000L

    private val repository = PortfolioRepository(
        transactionDao = FakeTransactionDao(),
        priceDao = FakePriceDao(),
        fetchMetaDao = FakeFetchMetaDao(),
        priceProvider = FakePriceProvider(Result.success(FetchedPrices(emptyMap(), now))),
        timeProvider = FakeTimeProvider(now),
    )

    private fun tx(
        metal: Metal,
        purity: GoldPurity?,
        type: TxType,
        qty: Double,
        amount: Double,
        date: String = "2026-01-10",
    ) = Transaction(0, metal, purity, type, qty, amount, LocalDate.parse(date))

    @Test
    fun `shows only the requested bucket's transactions`() = runTest {
        repository.saveTransaction(tx(Metal.GOLD, GoldPurity.K24, TxType.BUY, 8.0, 120_000.0))
        repository.saveTransaction(tx(Metal.GOLD, GoldPurity.K22, TxType.BUY, 5.0, 60_000.0))
        repository.saveTransaction(tx(Metal.SILVER, null, TxType.BUY, 100.0, 20_000.0))

        val vm = BucketDetailViewModel(repository, Bucket.GOLD_K24)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.loading)
        assertEquals(1, state.transactions.size)
        assertEquals(Bucket.GOLD_K24, state.transactions.single().bucket)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `holding carries realized and unrealized pl for the bucket`() = runTest {
        // Same worked fixture as the dashboard test: realized 5,000 / unrealized 2,500.
        repository.saveTransaction(tx(Metal.GOLD, GoldPurity.K22, TxType.BUY, 10.0, 70_000.0))
        repository.saveTransaction(tx(Metal.GOLD, GoldPurity.K22, TxType.SELL, 5.0, 40_000.0, "2026-03-10"))
        repository.setManualPrice(Bucket.GOLD_K22, 7_500.0)

        val vm = BucketDetailViewModel(repository, Bucket.GOLD_K22)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        val holding = state.holding!!
        assertEquals(5.0, holding.netQuantity, 1e-9)
        assertEquals(5_000.0, holding.realizedPl!!, 1e-9)
        assertEquals(2_500.0, holding.unrealizedPl!!, 1e-9)
        assertEquals(PriceSource.MANUAL, state.price!!.source)
        assertEquals(2, state.transactions.size)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `bucket with no transactions has null holding`() = runTest {
        val vm = BucketDetailViewModel(repository, Bucket.DIAMOND)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertNull(state.holding)
        assertTrue(state.transactions.isEmpty())
        assertFalse(state.loading)
        job.cancel()
        coroutineContext.cancelChildren()
    }
}
