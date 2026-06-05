package com.sagar.metalfolio.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.data.RefreshResult
import com.sagar.metalfolio.domain.PortfolioCalculator
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.BucketPrice
import com.sagar.metalfolio.domain.model.PortfolioSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Dashboard state: consolidated portfolio snapshot plus price-freshness meta.
 */
data class DashboardUiState(
    val snapshot: PortfolioSnapshot = EMPTY_SNAPSHOT,
    val prices: Map<Bucket, BucketPrice> = emptyMap(),
    val lastSuccessMillis: Long? = null,
    val lastError: String? = null,
    /** True until the first database emission arrives. */
    val loading: Boolean = true,
    /** True while a manual refresh is in flight. */
    val refreshing: Boolean = false,
) {
    companion object {
        /** Derived from the calculator so the empty default can never drift from it. */
        val EMPTY_SNAPSHOT: PortfolioSnapshot = PortfolioCalculator.snapshot(emptyList(), emptyMap())
    }
}

class DashboardViewModel(
    private val repository: PortfolioRepository,
) : ViewModel() {

    private val refreshing = MutableStateFlow(false)

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.observeTransactions(),
        repository.observePrices(),
        repository.observeFetchMeta(),
        refreshing,
    ) { transactions, prices, meta, isRefreshing ->
        DashboardUiState(
            snapshot = PortfolioCalculator.snapshot(
                transactions,
                prices.mapValues { (_, price) -> price.pricePerUnit },
            ),
            prices = prices,
            lastSuccessMillis = meta?.lastSuccessMillis,
            lastError = meta?.lastError,
            loading = false,
            refreshing = isRefreshing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    private val _userMessage = MutableStateFlow<String?>(null)

    /** One-shot user feedback from manual refresh; clear after showing. */
    val userMessage: StateFlow<String?> = _userMessage

    init {
        // Auto-fetch on app open. The repository's policy (24h staleness +
        // 60-min attempt floor) makes this safe to call on every dashboard
        // creation - quota is protected even across rapid recreations.
        viewModelScope.launch { repository.refreshIfStale() }
    }

    fun manualRefresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            val result = try {
                repository.manualRefresh()
            } finally {
                refreshing.value = false
            }
            _userMessage.value = when (result) {
                RefreshResult.Success -> "Prices updated"
                RefreshResult.Skipped -> "Prices are already fresh"
                RefreshResult.Throttled -> "Refresh is limited to once an hour - try again later"
                is RefreshResult.Failed -> "Refresh failed: ${result.message}"
            }
        }
    }

    fun clearMessage() {
        _userMessage.value = null
    }

    companion object {
        fun factory(repository: PortfolioRepository) = viewModelFactory {
            initializer { DashboardViewModel(repository) }
        }
    }
}
