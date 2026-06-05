package com.sagar.metalfolio.ui.transaction

import com.sagar.metalfolio.MainDispatcherRule
import com.sagar.metalfolio.data.FakeFetchMetaDao
import com.sagar.metalfolio.data.FakePriceDao
import com.sagar.metalfolio.data.FakePriceProvider
import com.sagar.metalfolio.data.FakeTimeProvider
import com.sagar.metalfolio.data.FakeTransactionDao
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.data.price.FetchedPrices
import com.sagar.metalfolio.domain.ValidationError
import com.sagar.metalfolio.domain.model.GoldPurity
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AddEditTransactionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate.parse("2026-06-05")
    private val repository = PortfolioRepository(
        transactionDao = FakeTransactionDao(),
        priceDao = FakePriceDao(),
        fetchMetaDao = FakeFetchMetaDao(),
        priceProvider = FakePriceProvider(Result.success(FetchedPrices(emptyMap(), 0L))),
        timeProvider = FakeTimeProvider(0L),
    )

    private fun vm(txId: Long = 0) =
        AddEditTransactionViewModel(repository, txId, todayProvider = { today })

    @Test
    fun `defaults - buy gold 24K dated today`() {
        val state = vm().uiState.value
        assertEquals(TxType.BUY, state.type)
        assertEquals(Metal.GOLD, state.metal)
        assertEquals(GoldPurity.K24, state.purity)
        assertEquals(today, state.date)
        assertFalse(state.isEdit)
    }

    @Test
    fun `edit prefill trims trailing zero decimals for editing`() = runTest {
        repository.saveTransaction(
            Transaction(
                id = 0,
                metal = Metal.GOLD,
                purity = GoldPurity.K22,
                type = TxType.BUY,
                quantity = 10.0,
                amountInr = 70_000.0,
                date = today,
            ),
        )

        val state = vm(txId = 1).uiState.first { it.isEdit }

        // Raw Double.toString would prefill "10.0" / "70000.0" - ugly to edit.
        assertEquals("10", state.quantityText)
        assertEquals("70000", state.amountText)
    }

    @Test
    fun `per-unit price derives live from quantity and amount`() {
        val v = vm()
        v.onQuantityChange("10")
        v.onAmountChange("62000")
        assertEquals(6200.0, v.uiState.value.perUnitPrice!!, 1e-9)
    }

    @Test
    fun `per-unit price is null while either field is empty or zero`() {
        val v = vm()
        v.onQuantityChange("10")
        assertNull(v.uiState.value.perUnitPrice)
        v.onAmountChange("0")
        assertNull(v.uiState.value.perUnitPrice)
        v.onQuantityChange("abc")
        v.onAmountChange("100")
        assertNull(v.uiState.value.perUnitPrice)
    }

    @Test
    fun `switching to a non-gold metal clears purity, back to gold restores a default`() {
        val v = vm()
        v.onMetalChange(Metal.SILVER)
        assertNull(v.uiState.value.purity)
        v.onMetalChange(Metal.GOLD)
        assertEquals(GoldPurity.K24, v.uiState.value.purity)
    }

    @Test
    fun `valid buy saves and signals done`() = runTest {
        val v = vm()
        v.onQuantityChange("10")
        v.onAmountChange("60000")
        v.onNoteChange("first coin")

        v.save()

        assertTrue(v.uiState.value.done)
        val stored = repository.observeTransactions().first().single()
        assertEquals(10.0, stored.quantity, 1e-9)
        assertEquals(60000.0, stored.amountInr, 1e-9)
        assertEquals("first coin", stored.note)
        assertEquals(today, stored.date)
    }

    @Test
    fun `unparseable quantity surfaces a validation error and does not save`() = runTest {
        val v = vm()
        v.onQuantityChange("")
        v.onAmountChange("60000")

        v.save()

        assertFalse(v.uiState.value.done)
        assertTrue(ValidationError.QUANTITY_MUST_BE_POSITIVE in v.uiState.value.errors)
        assertTrue(repository.observeTransactions().first().isEmpty())
    }

    @Test
    fun `sell beyond holdings is rejected with the held quantity for the message`() = runTest {
        repository.saveTransaction(goldBuy(qty = 10.0, amount = 60000.0))
        val v = vm()
        v.onTypeChange(TxType.SELL)
        v.onQuantityChange("12")
        v.onAmountChange("80000")

        v.save()

        assertFalse(v.uiState.value.done)
        assertTrue(ValidationError.SELL_EXCEEDS_HOLDINGS in v.uiState.value.errors)
        assertEquals(10.0, v.uiState.value.heldInBucket!!, 1e-9)
    }

    @Test
    fun `errors clear on the next successful save`() = runTest {
        val v = vm()
        v.onAmountChange("60000")
        v.save() // fails - no quantity
        assertTrue(v.uiState.value.errors.isNotEmpty())

        v.onQuantityChange("10")
        v.save()

        assertTrue(v.uiState.value.done)
        assertTrue(v.uiState.value.errors.isEmpty())
    }

    @Test
    fun `edit mode loads the stored transaction into the form`() = runTest {
        repository.saveTransaction(
            Transaction(
                id = 0,
                metal = Metal.SILVER,
                purity = null,
                type = TxType.BUY,
                quantity = 500.0,
                amountInr = 45000.0,
                date = LocalDate.parse("2026-02-14"),
                note = "bars",
            ),
        )
        val storedId = repository.observeTransactions().first().single().id

        val v = vm(txId = storedId)
        val state = v.uiState.value

        assertTrue(state.isEdit)
        assertEquals(Metal.SILVER, state.metal)
        assertNull(state.purity)
        // Prefill is editable text (DecimalText), not Double.toString.
        assertEquals("500", state.quantityText)
        assertEquals("45000", state.amountText)
        assertEquals(LocalDate.parse("2026-02-14"), state.date)
        assertEquals("bars", state.note)
    }

    @Test
    fun `editing updates the same row instead of inserting`() = runTest {
        repository.saveTransaction(goldBuy(qty = 10.0, amount = 60000.0))
        val storedId = repository.observeTransactions().first().single().id

        val v = vm(txId = storedId)
        v.onQuantityChange("11")
        v.onAmountChange("66000")
        v.save()

        val all = repository.observeTransactions().first()
        assertEquals(1, all.size)
        assertEquals(11.0, all.single().quantity, 1e-9)
        assertEquals(storedId, all.single().id)
    }

    @Test
    fun `delete removes the stored row and signals done`() = runTest {
        repository.saveTransaction(goldBuy(qty = 10.0, amount = 60000.0))
        val storedId = repository.observeTransactions().first().single().id

        val v = vm(txId = storedId)
        v.delete()

        assertTrue(v.uiState.value.done)
        assertTrue(repository.observeTransactions().first().isEmpty())
    }

    private fun goldBuy(qty: Double, amount: Double) = Transaction(
        id = 0,
        metal = Metal.GOLD,
        purity = GoldPurity.K24,
        type = TxType.BUY,
        quantity = qty,
        amountInr = amount,
        date = LocalDate.parse("2026-01-15"),
    )
}
