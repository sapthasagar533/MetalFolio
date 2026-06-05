package com.sagar.metalfolio.domain.model

/** Where the effective price of a bucket came from. */
enum class PriceSource { API, MANUAL }

/**
 * The effective current price of one bucket, in ₹ per unit (gram or carat).
 * A manual override, while set, always wins over the API price.
 */
data class BucketPrice(
    val bucket: Bucket,
    val pricePerUnit: Double,
    val source: PriceSource,
    /** When this price was produced (API timestamp or manual-set time). */
    val asOfMillis: Long?,
)
