package com.sagar.metalfolio.data.price

import com.sagar.metalfolio.domain.model.Bucket

/** One successful spot-price fetch. */
data class FetchedPrices(
    /** ₹ per gram for the gold buckets and silver. DIAMOND never appears here. */
    val pricesInrPerUnit: Map<Bucket, Double>,
    /** Price timestamp reported by the source. */
    val asOfMillis: Long,
)

/**
 * Abstraction over the spot-price source so it can be swapped without touching
 * the repository. Implementations must never throw - failures travel inside
 * the [Result].
 */
fun interface PriceProvider {
    suspend fun fetchPrices(): Result<FetchedPrices>
}
