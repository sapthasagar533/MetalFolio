package com.sagar.metalfolio.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.BucketPrice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One settings row per bucket; [price] is the effective price (manual wins). */
data class BucketPriceRow(
    val bucket: Bucket,
    val price: BucketPrice?,
)

data class SettingsUiState(
    val rows: List<BucketPriceRow> = emptyList(),
    val lastSuccessMillis: Long? = null,
    val loading: Boolean = true,
)

class SettingsViewModel(
    private val repository: PortfolioRepository,
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.observePrices(),
        repository.observeFetchMeta(),
    ) { prices, meta ->
        SettingsUiState(
            // Every bucket gets a row, priced or not - diamond starts unpriced.
            rows = Bucket.entries.map { BucketPriceRow(it, prices[it]) },
            lastSuccessMillis = meta?.lastSuccessMillis,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    private val _userMessage = MutableStateFlow<String?>(null)

    /** One-shot user feedback; clear after showing. */
    val userMessage: StateFlow<String?> = _userMessage

    fun setManualPrice(bucket: Bucket, priceText: String) {
        val price = priceText.trim().toDoubleOrNull()
        if (price == null || price <= 0.0) {
            _userMessage.value = "Enter a price greater than zero"
            return
        }
        viewModelScope.launch {
            repository.setManualPrice(bucket, price)
            _userMessage.value = "${bucket.displayName} manual price set"
        }
    }

    fun clearManualPrice(bucket: Bucket) {
        viewModelScope.launch {
            repository.clearManualPrice(bucket)
            _userMessage.value = "${bucket.displayName} override cleared"
        }
    }

    fun clearMessage() {
        _userMessage.value = null
    }

    companion object {
        fun factory(repository: PortfolioRepository) = viewModelFactory {
            initializer { SettingsViewModel(repository) }
        }
    }
}
