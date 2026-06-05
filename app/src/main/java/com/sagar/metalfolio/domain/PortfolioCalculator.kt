package com.sagar.metalfolio.domain

import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.Holding
import com.sagar.metalfolio.domain.model.PortfolioSnapshot
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import kotlin.math.abs

/**
 * The valuation engine. Pure Kotlin, no Android dependencies - the
 * highest-risk logic in the app, covered by worked numeric examples in
 * PortfolioCalculatorTest.
 *
 * Cost basis: AVERAGE COST, lifetime variant (v1 simplification, documented):
 *   avgCost = sum(BUY amounts) / sum(BUY quantities)   -- over ALL buys
 * Realized P/L applies that same lifetime average to every SELL, which means
 * the average can include buys made AFTER a sale. Chronology is deliberately
 * irrelevant; a time-aware running average (or FIFO) is a possible later change.
 *
 * Precondition: transactions have valid metal/purity combinations and
 * non-negative bucket states (enforced by [TransactionValidator] on write).
 */
object PortfolioCalculator {

    /** Tolerance for treating a Double quantity as zero. */
    private const val EPS = 1e-9

    /**
     * @param transactions all transactions (any order)
     * @param effectivePrices current price per unit (₹/g or ₹/ct) per bucket;
     *   missing entries mean "price unavailable", never a crash
     */
    fun snapshot(
        transactions: List<Transaction>,
        effectivePrices: Map<Bucket, Double>,
    ): PortfolioSnapshot {
        val holdings = transactions
            .groupBy { it.bucket }
            .map { (bucket, txs) -> holdingOf(bucket, txs, effectivePrices[bucket]) }
            .sortedBy { it.bucket.ordinal }

        // Buckets without a price contribute nothing to the total; the snapshot
        // flags that the total is partial via hasMissingPrices.
        val totalCurrentValue = holdings.sumOf { it.currentValue ?: 0.0 }
        val netInvested = holdings.sumOf { it.netInvested }
        val hasMissingPrices = holdings.any { it.currentValue == null }

        // A partial overall P/L would silently understate reality - null instead.
        val overallPl = if (hasMissingPrices) null else totalCurrentValue - netInvested
        val overallPlPercent = if (overallPl != null && netInvested > EPS) {
            overallPl / netInvested * 100.0
        } else {
            null
        }

        return PortfolioSnapshot(
            holdings = holdings,
            totalCurrentValue = totalCurrentValue,
            netInvested = netInvested,
            overallPl = overallPl,
            overallPlPercent = overallPlPercent,
            hasMissingPrices = hasMissingPrices,
        )
    }

    private fun holdingOf(bucket: Bucket, txs: List<Transaction>, pricePerUnit: Double?): Holding {
        val buys = txs.filter { it.type == TxType.BUY }
        val sells = txs.filter { it.type == TxType.SELL }

        val buyQty = buys.sumOf { it.quantity }
        val buyAmount = buys.sumOf { it.amountInr }
        val sellQty = sells.sumOf { it.quantity }
        val sellAmount = sells.sumOf { it.amountInr }
        val netQty = buyQty - sellQty

        // Cost basis undefined without buys (never divide by zero).
        val avgCost = if (buyQty > EPS) buyAmount / buyQty else null

        // A sold-out bucket is worth exactly zero whether or not a price exists.
        val soldOut = abs(netQty) < EPS
        val currentValue = when {
            soldOut -> 0.0
            pricePerUnit != null -> netQty * pricePerUnit
            else -> null
        }
        val unrealizedPl = when {
            soldOut -> 0.0
            currentValue != null && avgCost != null -> currentValue - netQty * avgCost
            else -> null
        }
        val realizedPl = when {
            sells.isEmpty() -> 0.0
            avgCost != null -> sellAmount - sellQty * avgCost
            else -> null // sells without any cost basis: undefined, not NaN
        }

        return Holding(
            bucket = bucket,
            buyQuantity = buyQty,
            buyAmount = buyAmount,
            sellQuantity = sellQty,
            sellAmount = sellAmount,
            netQuantity = netQty,
            avgCostPerUnit = avgCost,
            currentPricePerUnit = pricePerUnit,
            currentValue = currentValue,
            unrealizedPl = unrealizedPl,
            realizedPl = realizedPl,
        )
    }
}
