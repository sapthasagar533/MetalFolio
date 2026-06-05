package com.sagar.metalfolio.domain.model

/**
 * A valuation bucket - the unit at which holdings are aggregated and priced.
 *
 * Each gold purity is its OWN bucket because 22K and 24K trade at different
 * spot prices: they must never share an average cost or a current price.
 */
enum class Bucket(
    val metal: Metal,
    val purity: GoldPurity?,
    val displayName: String,
) {
    GOLD_K24(Metal.GOLD, GoldPurity.K24, "Gold 24K"),
    GOLD_K22(Metal.GOLD, GoldPurity.K22, "Gold 22K"),
    GOLD_K18(Metal.GOLD, GoldPurity.K18, "Gold 18K"),
    SILVER(Metal.SILVER, null, "Silver"),
    DIAMOND(Metal.DIAMOND, null, "Diamond"),
    ;

    val unitLabel: String get() = metal.unitLabel

    companion object {
        /**
         * Maps a (metal, purity) pair to its bucket.
         * GOLD requires a purity; SILVER/DIAMOND require none.
         */
        fun from(metal: Metal, purity: GoldPurity?): Bucket = when (metal) {
            Metal.GOLD -> when (purity) {
                GoldPurity.K24 -> GOLD_K24
                GoldPurity.K22 -> GOLD_K22
                GoldPurity.K18 -> GOLD_K18
                null -> throw IllegalArgumentException("Gold requires a purity")
            }
            Metal.SILVER -> {
                require(purity == null) { "Purity applies to gold only" }
                SILVER
            }
            Metal.DIAMOND -> {
                require(purity == null) { "Purity applies to gold only" }
                DIAMOND
            }
        }
    }
}
