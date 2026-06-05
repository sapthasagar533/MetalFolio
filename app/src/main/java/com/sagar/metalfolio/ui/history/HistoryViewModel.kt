package com.sagar.metalfolio.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Chronological transaction list with independent metal and type filters. */
data class HistoryUiState(
    val items: List<Transaction> = emptyList(),
    val filterMetal: Metal? = null,
    val filterType: TxType? = null,
    /** True until the first database emission arrives. */
    val loading: Boolean = true,
)

class HistoryViewModel(
    repository: PortfolioRepository,
) : ViewModel() {

    private val filterMetal = MutableStateFlow<Metal?>(null)
    private val filterType = MutableStateFlow<TxType?>(null)

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.observeTransactions(),
        filterMetal,
        filterType,
    ) { transactions, metal, type ->
        HistoryUiState(
            items = transactions.filter {
                (metal == null || it.metal == metal) && (type == null || it.type == type)
            },
            filterMetal = metal,
            filterType = type,
            loading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    /** null clears the filter. */
    fun setMetalFilter(metal: Metal?) {
        filterMetal.value = metal
    }

    /** null clears the filter. */
    fun setTypeFilter(type: TxType?) {
        filterType.value = type
    }

    companion object {
        fun factory(repository: PortfolioRepository) = viewModelFactory {
            initializer { HistoryViewModel(repository) }
        }
    }
}
