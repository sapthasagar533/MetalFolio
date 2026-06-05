package com.sagar.metalfolio.ui.history

import com.sagar.metalfolio.MainDispatcherRule
import com.sagar.metalfolio.data.FakeFetchMetaDao
import com.sagar.metalfolio.data.FakePriceDao
import com.sagar.metalfolio.data.FakePriceProvider
import com.sagar.metalfolio.data.FakeTimeProvider
import com.sagar.metalfolio.data.FakeTransactionDao
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.data.price.FetchedPrices
import com.sagar.metalfolio.domain.model.GoldPurity
import com.sagar.metalfolio.domain.model.Metal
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
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = PortfolioRepository(
        transactionDao = FakeTransactionDao(),
        priceDao = FakePriceDao(),
        fetchMetaDao = FakeFetchMetaDao(),
        priceProvider = FakePriceProvider(Result.success(FetchedPrices(emptyMap(), 0L))),
        timeProvider = FakeTimeProvider(0L),
    )

    private suspend fun seed() {
        repository.saveTransaction(tx(Metal.GOLD, GoldPurity.K24, TxType.BUY, "2026-01-10"))
        repository.saveTransaction(tx(Metal.GOLD, GoldPurity.K22, TxType.SELL, "2026-02-10"))
        repository.saveTransaction(tx(Metal.SILVER, null, TxType.BUY, "2026-03-10"))
        repository.saveTransaction(tx(Metal.DIAMOND, null, TxType.BUY, "2026-04-10"))
    }

    @Test
    fun `no filters - all transactions, newest first`() = runTest {
        seed()
        val vm = HistoryViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(4, state.items.size)
        assertEquals(LocalDate.parse("2026-04-10"), state.items.first().date)
        assertFalse(state.loading)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `metal filter narrows to that metal across purities`() = runTest {
        seed()
        val vm = HistoryViewModel(repository)
        val job = launch { vm.uiState.collect {} }

        vm.setMetalFilter(Metal.GOLD)
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.items.size)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `type filter and metal filter combine`() = runTest {
        seed()
        val vm = HistoryViewModel(repository)
        val job = launch { vm.uiState.collect {} }

        vm.setMetalFilter(Metal.GOLD)
        vm.setTypeFilter(TxType.SELL)
        advanceUntilIdle()

        val items = vm.uiState.value.items
        assertEquals(1, items.size)
        assertEquals(GoldPurity.K22, items.single().purity)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `clearing filters restores the full list`() = runTest {
        seed()
        val vm = HistoryViewModel(repository)
        val job = launch { vm.uiState.collect {} }

        vm.setMetalFilter(Metal.GOLD)
        vm.setTypeFilter(TxType.SELL)
        vm.setMetalFilter(null)
        vm.setTypeFilter(null)
        advanceUntilIdle()

        assertEquals(4, vm.uiState.value.items.size)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    private fun tx(metal: Metal, purity: GoldPurity?, type: TxType, date: String) = Transaction(
        id = 0,
        metal = metal,
        purity = purity,
        type = type,
        quantity = 10.0,
        amountInr = 60000.0,
        date = LocalDate.parse(date),
    )
}
