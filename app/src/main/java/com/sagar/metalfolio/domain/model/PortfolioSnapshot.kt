package com.sagar.metalfolio.domain.model

/**
 * Consolidated view across all buckets, in INR.
 *
 * @param totalCurrentValue sum of bucket current values that ARE priceable;
 *   buckets with a missing price contribute nothing (see [hasMissingPrices])
 * @param overallPl null when any held bucket lacks a price - a partial total
 *   would silently understate the truth
 * @param overallPlPercent percentage of [netInvested]; null when [overallPl]
 *   is null or netInvested <= 0 (division undefined / meaningless)
 */
data class PortfolioSnapshot(
    val holdings: List<Holding>,
    val totalCurrentValue: Double,
    val netInvested: Double,
    val overallPl: Double?,
    val overallPlPercent: Double?,
    val hasMissingPrices: Boolean,
)
