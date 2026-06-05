package com.sagar.metalfolio.ui.settings

import com.sagar.metalfolio.MainDispatcherRule
import com.sagar.metalfolio.data.FakeFetchMetaDao
import com.sagar.metalfolio.data.FakePriceDao
import com.sagar.metalfolio.data.FakePriceProvider
import com.sagar.metalfolio.data.FakeTimeProvider
import com.sagar.metalfolio.data.FakeTransactionDao
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.data.db.PriceEntity
import com.sagar.metalfolio.data.price.FetchedPrices
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.PriceSource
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
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = 1_780_000_000_000L

    private val priceDao = FakePriceDao()
    private val repository = PortfolioRepository(
        transactionDao = FakeTransactionDao(),
        priceDao = priceDao,
        fetchMetaDao = FakeFetchMetaDao(),
        priceProvider = FakePriceProvider(Result.success(FetchedPrices(emptyMap(), now))),
        timeProvider = FakeTimeProvider(now),
    )

    @Test
    fun `rows list all five buckets even when unpriced`() = runTest {
        val vm = SettingsViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.loading)
        assertEquals(Bucket.entries.toList(), state.rows.map { it.bucket })
        assertTrue(state.rows.all { it.price == null })
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `valid manual price writes through and shows as manual`() = runTest {
        val vm = SettingsViewModel(repository)
        val job = launch { vm.uiState.collect {} }

        vm.setManualPrice(Bucket.DIAMOND, "52000")
        advanceUntilIdle()

        val row = vm.uiState.value.rows.single { it.bucket == Bucket.DIAMOND }
        assertEquals(52_000.0, row.price!!.pricePerUnit, 0.0)
        assertEquals(PriceSource.MANUAL, row.price!!.source)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `unparseable price is rejected with a message and no write`() = runTest {
        val vm = SettingsViewModel(repository)
        val job = launch { vm.uiState.collect {} }

        vm.setManualPrice(Bucket.DIAMOND, "abc")
        advanceUntilIdle()

        assertTrue(vm.userMessage.value!!.contains("greater than zero"))
        assertNull(vm.uiState.value.rows.single { it.bucket == Bucket.DIAMOND }.price)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `zero or negative price is rejected with a message and no write`() = runTest {
        val vm = SettingsViewModel(repository)
        val job = launch { vm.uiState.collect {} }

        vm.setManualPrice(Bucket.SILVER, "0")
        advanceUntilIdle()
        assertTrue(vm.userMessage.value!!.contains("greater than zero"))

        vm.setManualPrice(Bucket.SILVER, "-5")
        advanceUntilIdle()

        assertNull(vm.uiState.value.rows.single { it.bucket == Bucket.SILVER }.price)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `clearing a manual override reverts to the api price underneath`() = runTest {
        // API price 13,000 with a manual 15,000 override on top.
        priceDao.upsert(
            PriceEntity(
                bucket = Bucket.GOLD_K24,
                apiPriceInr = 13_000.0,
                apiAsOfMillis = now,
                manualPriceInr = 15_000.0,
                manualSetAtMillis = now,
            ),
        )
        val vm = SettingsViewModel(repository)
        val job = launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(PriceSource.MANUAL, vm.uiState.value.rows.single { it.bucket == Bucket.GOLD_K24 }.price!!.source)

        vm.clearManualPrice(Bucket.GOLD_K24)
        advanceUntilIdle()

        val price = vm.uiState.value.rows.single { it.bucket == Bucket.GOLD_K24 }.price!!
        assertEquals(PriceSource.API, price.source)
        assertEquals(13_000.0, price.pricePerUnit, 0.0)
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun `clearMessage resets the one-shot message`() = runTest {
        val vm = SettingsViewModel(repository)
        val job = launch { vm.uiState.collect {} }

        vm.setManualPrice(Bucket.DIAMOND, "abc")
        advanceUntilIdle()
        vm.clearMessage()

        assertNull(vm.userMessage.value)
        job.cancel()
        coroutineContext.cancelChildren()
    }
}
