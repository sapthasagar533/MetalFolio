package com.sagar.metalfolio.domain.model

/**
 * The three asset types tracked by the app.
 *
 * GOLD and SILVER are spot-valued via the price API; DIAMOND is manually
 * valued by the user. Designed as an enum so new metals are additive.
 */
enum class Metal(
    val displayName: String,
    /** Unit of quantity: grams for gold/silver, carats for diamond. */
    val unitLabel: String,
    /** True when the current price comes from the spot-price API. */
    val isSpotPriced: Boolean,
) {
    GOLD(displayName = "Gold", unitLabel = "g", isSpotPriced = true),
    SILVER(displayName = "Silver", unitLabel = "g", isSpotPriced = true),
    DIAMOND(displayName = "Diamond", unitLabel = "ct", isSpotPriced = false),
}
