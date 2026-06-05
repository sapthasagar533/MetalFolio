package com.sagar.metalfolio.domain

import com.sagar.metalfolio.domain.model.GoldPurity
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransactionValidatorTest {

    private fun tx(
        id: Long = 0,
        metal: Metal = Metal.GOLD,
        purity: GoldPurity? = GoldPurity.K24,
        type: TxType = TxType.BUY,
        qty: Double = 10.0,
        amount: Double = 60000.0,
    ) = Transaction(
        id = id,
        metal = metal,
        purity = purity,
        type = type,
        quantity = qty,
        amountInr = amount,
        date = LocalDate.parse("2026-01-15"),
    )

    @Test
    fun `valid buy passes`() {
        assertTrue(TransactionValidator.validate(tx(), emptyList()).isEmpty())
    }

    @Test
    fun `zero quantity rejected`() {
        val errors = TransactionValidator.validate(tx(qty = 0.0), emptyList())
        assertEquals(listOf(ValidationError.QUANTITY_MUST_BE_POSITIVE), errors)
    }

    @Test
    fun `negative amount rejected`() {
        val errors = TransactionValidator.validate(tx(amount = -5.0), emptyList())
        assertEquals(listOf(ValidationError.AMOUNT_MUST_BE_POSITIVE), errors)
    }

    @Test
    fun `gold without purity rejected`() {
        val errors = TransactionValidator.validate(tx(purity = null), emptyList())
        assertEquals(listOf(ValidationError.PURITY_REQUIRED_FOR_GOLD), errors)
    }

    @Test
    fun `non-gold with purity rejected`() {
        val errors = TransactionValidator.validate(
            tx(metal = Metal.SILVER, purity = GoldPurity.K22),
            emptyList(),
        )
        assertEquals(listOf(ValidationError.PURITY_ONLY_FOR_GOLD), errors)
    }

    @Test
    fun `sell within holdings passes`() {
        val existing = listOf(tx(id = 1, qty = 10.0))
        val errors = TransactionValidator.validate(tx(type = TxType.SELL, qty = 8.0), existing)
        assertTrue(errors.isEmpty())
    }

    @Test
    fun `sell more than held rejected`() {
        val existing = listOf(tx(id = 1, qty = 10.0))
        val errors = TransactionValidator.validate(tx(type = TxType.SELL, qty = 12.0), existing)
        assertEquals(listOf(ValidationError.SELL_EXCEEDS_HOLDINGS), errors)
    }

    @Test
    fun `sell checks the candidate's own bucket, not other purities`() {
        val existing = listOf(tx(id = 1, qty = 10.0, purity = GoldPurity.K24))
        // Nothing held in 22K - selling 22K must fail even though 24K has 10g.
        val errors = TransactionValidator.validate(
            tx(type = TxType.SELL, qty = 5.0, purity = GoldPurity.K22),
            existing,
        )
        assertEquals(listOf(ValidationError.SELL_EXCEEDS_HOLDINGS), errors)
    }

    @Test
    fun `editing a sell excludes its own stored row from the held computation`() {
        val existing = listOf(
            tx(id = 1, qty = 10.0),                          // buy 10
            tx(id = 2, type = TxType.SELL, qty = 4.0, amount = 28000.0), // stored sell 4
        )
        // Editing id=2 from 4g up to 10g: held without the old row is 10g - valid.
        val edited = tx(id = 2, type = TxType.SELL, qty = 10.0, amount = 70000.0)
        assertTrue(TransactionValidator.validate(edited, existing).isEmpty())
    }

    @Test
    fun `selling the exact held quantity passes`() {
        val existing = listOf(tx(id = 1, qty = 10.0))
        val errors = TransactionValidator.validate(tx(type = TxType.SELL, qty = 10.0), existing)
        assertTrue(errors.isEmpty())
    }
}
