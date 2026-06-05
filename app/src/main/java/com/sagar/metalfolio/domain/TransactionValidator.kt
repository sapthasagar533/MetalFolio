package com.sagar.metalfolio.domain

import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType

/** Why a transaction was rejected. */
enum class ValidationError {
    QUANTITY_MUST_BE_POSITIVE,
    AMOUNT_MUST_BE_POSITIVE,
    PURITY_REQUIRED_FOR_GOLD,
    PURITY_ONLY_FOR_GOLD,

    /** SELL quantity exceeds what is currently held in that bucket. */
    SELL_EXCEEDS_HOLDINGS,
}

/**
 * Pre-persistence validation. Selling more than held is blocked outright:
 * negative holdings make average-cost math meaningless.
 */
object TransactionValidator {

    private const val EPS = 1e-9

    /**
     * @param candidate the transaction being created or edited
     * @param allTransactions current persisted transactions; when editing, the
     *   stored row with the same id as [candidate] is excluded automatically
     *   (new transactions carry id 0, which never matches a stored row)
     * @return empty list when valid
     */
    fun validate(
        candidate: Transaction,
        allTransactions: List<Transaction>,
    ): List<ValidationError> {
        val errors = mutableListOf<ValidationError>()

        if (candidate.quantity <= 0.0) errors += ValidationError.QUANTITY_MUST_BE_POSITIVE
        if (candidate.amountInr <= 0.0) errors += ValidationError.AMOUNT_MUST_BE_POSITIVE
        when (candidate.metal) {
            Metal.GOLD -> if (candidate.purity == null) errors += ValidationError.PURITY_REQUIRED_FOR_GOLD
            else -> if (candidate.purity != null) errors += ValidationError.PURITY_ONLY_FOR_GOLD
        }

        // Basic problems may make the bucket itself undefined - stop here.
        if (errors.isNotEmpty()) return errors

        if (candidate.type == TxType.SELL) {
            val bucket = candidate.bucket
            val held = allTransactions
                .asSequence()
                .filter { it.id != candidate.id } // exclude own stored row on edit
                .filter { it.bucket == bucket }
                .sumOf { if (it.type == TxType.BUY) it.quantity else -it.quantity }
            if (candidate.quantity > held + EPS) {
                errors += ValidationError.SELL_EXCEEDS_HOLDINGS
            }
        }

        return errors
    }
}
