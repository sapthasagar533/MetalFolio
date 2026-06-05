package com.sagar.metalfolio.domain

import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.GoldPurity
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Worked numeric examples for the valuation engine - the acceptance criteria
 * for the core of the app. Money asserts use a ₹0.01 tolerance (Double error
 * at lakh/crore scale is ~1e-9 ₹; see plan "Money representation").
 */
class PortfolioCalculatorTest {

    private val eps = 0.01

    private var nextId = 1L
    private fun tx(
        metal: Metal,
        purity: GoldPurity? = null,
        type: TxType,
        qty: Double,
        amount: Double,
        date: String = "2026-01-15",
    ) = Transaction(
        id = nextId++,
        metal = metal,
        purity = purity,
        type = type,
        quantity = qty,
        amountInr = amount,
        date = LocalDate.parse(date),
    )

    private fun goldBuy(qty: Double, amount: Double, purity: GoldPurity = GoldPurity.K24, date: String = "2026-01-15") =
        tx(Metal.GOLD, purity, TxType.BUY, qty, amount, date)

    private fun goldSell(qty: Double, amount: Double, purity: GoldPurity = GoldPurity.K24, date: String = "2026-02-15") =
        tx(Metal.GOLD, purity, TxType.SELL, qty, amount, date)

    // ------------------------------------------------------------------
    // 1. Spec worked example: buy 10g @ ₹60,000, buy 5g @ ₹33,000,
    //    sell 4g @ ₹27,000, spot ₹6,800/g.
    // ------------------------------------------------------------------

    @Test
    fun `spec example - net quantity`() {
        val snap = PortfolioCalculator.snapshot(specExample(), mapOf(Bucket.GOLD_K24 to 6800.0))
        val h = snap.holdings.single()
        assertEquals(11.0, h.netQuantity, eps)
    }

    @Test
    fun `spec example - average cost over buys only`() {
        val snap = PortfolioCalculator.snapshot(specExample(), mapOf(Bucket.GOLD_K24 to 6800.0))
        val h = snap.holdings.single()
        // (60,000 + 33,000) / (10 + 5) = 6,200
        assertEquals(6200.0, h.avgCostPerUnit!!, eps)
    }

    @Test
    fun `spec example - current value`() {
        val snap = PortfolioCalculator.snapshot(specExample(), mapOf(Bucket.GOLD_K24 to 6800.0))
        val h = snap.holdings.single()
        // 11 x 6,800 = 74,800
        assertEquals(74800.0, h.currentValue!!, eps)
    }

    @Test
    fun `spec example - unrealized P&L`() {
        val snap = PortfolioCalculator.snapshot(specExample(), mapOf(Bucket.GOLD_K24 to 6800.0))
        val h = snap.holdings.single()
        // 74,800 - 11 x 6,200 = 6,600
        assertEquals(6600.0, h.unrealizedPl!!, eps)
    }

    @Test
    fun `spec example - realized P&L uses lifetime average cost`() {
        val snap = PortfolioCalculator.snapshot(specExample(), mapOf(Bucket.GOLD_K24 to 6800.0))
        val h = snap.holdings.single()
        // 27,000 - 4 x 6,200 = 2,200
        assertEquals(2200.0, h.realizedPl!!, eps)
    }

    @Test
    fun `spec example - portfolio totals and overall P&L`() {
        val snap = PortfolioCalculator.snapshot(specExample(), mapOf(Bucket.GOLD_K24 to 6800.0))
        assertEquals(74800.0, snap.totalCurrentValue, eps)
        // net invested = 93,000 - 27,000 = 66,000
        assertEquals(66000.0, snap.netInvested, eps)
        // overall = 74,800 - 66,000 = 8,800 = unrealized 6,600 + realized 2,200
        assertEquals(8800.0, snap.overallPl!!, eps)
        // 8,800 / 66,000 = 13.3333...%
        assertEquals(13.3333, snap.overallPlPercent!!, 0.001)
        assertFalse(snap.hasMissingPrices)
    }

    private fun specExample() = listOf(
        goldBuy(qty = 10.0, amount = 60000.0, date = "2026-01-05"),
        goldBuy(qty = 5.0, amount = 33000.0, date = "2026-01-20"),
        goldSell(qty = 4.0, amount = 27000.0, date = "2026-02-10"),
    )

    // ------------------------------------------------------------------
    // 2. Zero holdings
    // ------------------------------------------------------------------

    @Test
    fun `empty portfolio - all zeros, no missing prices`() {
        val snap = PortfolioCalculator.snapshot(emptyList(), emptyMap())
        assertTrue(snap.holdings.isEmpty())
        assertEquals(0.0, snap.totalCurrentValue, eps)
        assertEquals(0.0, snap.netInvested, eps)
        assertEquals(0.0, snap.overallPl!!, eps)
        assertNull(snap.overallPlPercent) // nothing invested - percentage undefined
        assertFalse(snap.hasMissingPrices)
    }

    @Test
    fun `sold-out bucket with NO price available is still worth exactly zero`() {
        val txs = listOf(
            goldBuy(qty = 10.0, amount = 60000.0),
            goldSell(qty = 10.0, amount = 65000.0),
        )
        val snap = PortfolioCalculator.snapshot(txs, emptyMap()) // price missing
        val h = snap.holdings.single()
        assertEquals(0.0, h.netQuantity, eps)
        assertEquals(0.0, h.currentValue!!, eps) // 0 x anything = 0
        assertEquals(0.0, h.unrealizedPl!!, eps)
        assertEquals(5000.0, h.realizedPl!!, eps) // 65,000 - 10 x 6,000
        assertFalse(snap.hasMissingPrices) // nothing held -> no price needed
        assertEquals(0.0, snap.totalCurrentValue, eps)
        // net invested = 60,000 - 65,000 = -5,000; overall = 0 - (-5,000) = 5,000
        assertEquals(5000.0, snap.overallPl!!, eps)
        assertNull(snap.overallPlPercent) // netInvested <= 0 - percentage meaningless
    }

    // ------------------------------------------------------------------
    // 3. Interleaved buy -> sell -> buy pins the LIFETIME-average choice
    //    (documented v1 simplification: the average includes buys made
    //    after the sale; a running average would give realized = 5,000)
    // ------------------------------------------------------------------

    @Test
    fun `interleaved buy-sell-buy uses lifetime average, not running average`() {
        val txs = listOf(
            goldBuy(qty = 10.0, amount = 60000.0, date = "2026-01-05"),
            goldSell(qty = 5.0, amount = 35000.0, date = "2026-01-20"),
            goldBuy(qty = 10.0, amount = 70000.0, date = "2026-02-05"),
        )
        val snap = PortfolioCalculator.snapshot(txs, mapOf(Bucket.GOLD_K24 to 7000.0))
        val h = snap.holdings.single()
        // lifetime avg = (60,000 + 70,000) / 20 = 6,500
        assertEquals(6500.0, h.avgCostPerUnit!!, eps)
        assertEquals(15.0, h.netQuantity, eps)
        // realized = 35,000 - 5 x 6,500 = 2,500 (NOT 5,000)
        assertEquals(2500.0, h.realizedPl!!, eps)
        // value = 15 x 7,000 = 105,000; unrealized = 105,000 - 15 x 6,500 = 7,500
        assertEquals(105000.0, h.currentValue!!, eps)
        assertEquals(7500.0, h.unrealizedPl!!, eps)
    }

    // ------------------------------------------------------------------
    // 4. Missing price for a HELD bucket
    // ------------------------------------------------------------------

    @Test
    fun `missing price - bucket value null, total sums the rest, overall P&L null`() {
        val txs = listOf(
            goldBuy(qty = 10.0, amount = 60000.0),
            tx(Metal.SILVER, null, TxType.BUY, qty = 1000.0, amount = 80000.0),
        )
        // no SILVER price supplied
        val snap = PortfolioCalculator.snapshot(txs, mapOf(Bucket.GOLD_K24 to 6800.0))

        val silver = snap.holdings.single { it.bucket == Bucket.SILVER }
        assertNull(silver.currentPricePerUnit)
        assertNull(silver.currentValue)
        assertNull(silver.unrealizedPl)

        assertTrue(snap.hasMissingPrices)
        assertEquals(68000.0, snap.totalCurrentValue, eps) // gold only
        assertEquals(140000.0, snap.netInvested, eps)
        assertNull(snap.overallPl) // a partial figure would lie
        assertNull(snap.overallPlPercent)
    }

    // ------------------------------------------------------------------
    // 5. Sell everything (price available)
    // ------------------------------------------------------------------

    @Test
    fun `fully sold out with price - zero value, realized only`() {
        val txs = listOf(
            goldBuy(qty = 10.0, amount = 60000.0),
            goldSell(qty = 10.0, amount = 65000.0),
        )
        val snap = PortfolioCalculator.snapshot(txs, mapOf(Bucket.GOLD_K24 to 7000.0))
        val h = snap.holdings.single()
        assertEquals(0.0, h.netQuantity, eps)
        assertEquals(0.0, h.currentValue!!, eps)
        assertEquals(0.0, h.unrealizedPl!!, eps)
        assertEquals(5000.0, h.realizedPl!!, eps)
    }

    // ------------------------------------------------------------------
    // 6. Purity buckets never mix
    // ------------------------------------------------------------------

    @Test
    fun `22K and 24K are isolated buckets with their own prices`() {
        val txs = listOf(
            goldBuy(qty = 10.0, amount = 55000.0, purity = GoldPurity.K22),
            goldBuy(qty = 10.0, amount = 60000.0, purity = GoldPurity.K24),
        )
        val prices = mapOf(Bucket.GOLD_K22 to 5900.0, Bucket.GOLD_K24 to 6800.0)
        val snap = PortfolioCalculator.snapshot(txs, prices)

        assertEquals(2, snap.holdings.size)
        val k22 = snap.holdings.single { it.bucket == Bucket.GOLD_K22 }
        val k24 = snap.holdings.single { it.bucket == Bucket.GOLD_K24 }

        assertEquals(59000.0, k22.currentValue!!, eps) // 10 x 5,900 - never the 24K rate
        assertEquals(4000.0, k22.unrealizedPl!!, eps)
        assertEquals(68000.0, k24.currentValue!!, eps)
        assertEquals(8000.0, k24.unrealizedPl!!, eps)

        assertEquals(127000.0, snap.totalCurrentValue, eps)
        assertEquals(115000.0, snap.netInvested, eps)
        assertEquals(12000.0, snap.overallPl!!, eps)
        assertEquals(10.4348, snap.overallPlPercent!!, 0.001) // 12,000/115,000
    }

    // ------------------------------------------------------------------
    // 7. Diamond: carats + manual price
    // ------------------------------------------------------------------

    @Test
    fun `diamond valued by manual price per carat`() {
        val txs = listOf(tx(Metal.DIAMOND, null, TxType.BUY, qty = 2.5, amount = 250000.0))
        val snap = PortfolioCalculator.snapshot(txs, mapOf(Bucket.DIAMOND to 120000.0))
        val h = snap.holdings.single()
        assertEquals(100000.0, h.avgCostPerUnit!!, eps) // 250,000 / 2.5
        assertEquals(300000.0, h.currentValue!!, eps)   // 2.5 x 120,000
        assertEquals(50000.0, h.unrealizedPl!!, eps)
    }

    // ------------------------------------------------------------------
    // 8. Defensive: cost basis undefined without buys
    // ------------------------------------------------------------------

    @Test
    fun `sell-only bucket (corrupt state) - avg cost and realized are null, never NaN`() {
        // The validator blocks this via the UI; the calculator must still not
        // divide by zero if it ever meets such data.
        val txs = listOf(goldSell(qty = 5.0, amount = 35000.0))
        val snap = PortfolioCalculator.snapshot(txs, mapOf(Bucket.GOLD_K24 to 7000.0))
        val h = snap.holdings.single()
        assertNull(h.avgCostPerUnit)
        assertNull(h.realizedPl)
    }
}
