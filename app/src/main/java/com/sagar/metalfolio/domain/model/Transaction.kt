package com.sagar.metalfolio.domain.model

import java.time.LocalDate

/**
 * A single BUY or SELL.
 *
 * @param quantity grams (gold/silver) or carats (diamond); must be > 0
 * @param amountInr total transaction value in INR; must be > 0
 *
 * Validity (positive numbers, purity rules, sell <= held) is enforced by
 * [com.sagar.metalfolio.domain.TransactionValidator] before persistence.
 */
data class Transaction(
    val id: Long = 0,
    val metal: Metal,
    val purity: GoldPurity?,
    val type: TxType,
    val quantity: Double,
    val amountInr: Double,
    val date: LocalDate,
    val note: String? = null,
) {
    /** Valuation bucket; throws for invalid metal/purity combos (validator prevents them). */
    val bucket: Bucket get() = Bucket.from(metal, purity)

    /** Derived per-unit price (₹/g or ₹/ct) of this transaction. */
    val pricePerUnit: Double get() = amountInr / quantity
}
