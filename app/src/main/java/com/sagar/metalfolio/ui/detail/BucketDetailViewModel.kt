package com.sagar.metalfolio.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.domain.PortfolioCalculator
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.BucketPrice
import com.sagar.metalfolio.domain.model.Holding
import com.sagar.metalfolio.domain.model.Transaction
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Drill-down state for one valuation bucket. */
data class BucketDetailUiState(
    val bucket: Bucket,
    val holding: Holding? = null,
    val price: BucketPrice? = null,
    val transactions: List<Transaction> = emptyList(),
    val loading: Boolean = true,
)

class BucketDetailViewModel(
    repository: PortfolioRepository,
    val bucket: Bucket,
) : ViewModel() {

    val uiState: StateFlow<BucketDetailUiState> = combine(
        repository.observeTransactions(),
        repository.observePrices(),
    ) { transactions, prices ->
        val bucketTxs = transactions.filter { it.bucket == bucket }
        BucketDetailUiState(
            bucket = bucket,
            // Snapshot of just this bucket's transactions: same numbers the
            // dashboard computes, scoped to one holding.
            holding = PortfolioCalculator.snapshot(
                bucketTxs,
                prices.mapValues { (_, price) -> price.pricePerUnit },
            ).holdings.singleOrNull(),
            price = prices[bucket],
            transactions = bucketTxs,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BucketDetailUiState(bucket))

    companion object {
        fun factory(repository: PortfolioRepository, bucket: Bucket) = viewModelFactory {
            initializer { BucketDetailViewModel(repository, bucket) }
        }
    }
}
