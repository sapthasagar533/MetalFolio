package com.sagar.metalfolio.domain.model

/**
 * Aggregated position of one valuation bucket.
 *
 * Nullable fields are null when they cannot be computed:
 * - [avgCostPerUnit]/[realizedPl]: no BUY transactions exist (cost basis undefined)
 * - [currentPricePerUnit]/[currentValue]/[unrealizedPl]: no price available
 *   (exception: a fully sold-out bucket is worth exactly 0 with or without a price)
 */
data class Holding(
    val bucket: Bucket,
    val buyQuantity: Double,
    val buyAmount: Double,
    val sellQuantity: Double,
    val sellAmount: Double,
    val netQuantity: Double,
    val avgCostPerUnit: Double?,
    val currentPricePerUnit: Double?,
    val currentValue: Double?,
    val unrealizedPl: Double?,
    val realizedPl: Double?,
) {
    /** Money put into this bucket net of sale proceeds. */
    val netInvested: Double get() = buyAmount - sellAmount
}
