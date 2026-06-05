package com.sagar.metalfolio.ui.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.domain.TransactionValidator
import com.sagar.metalfolio.domain.ValidationError
import com.sagar.metalfolio.domain.model.GoldPurity
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import com.sagar.metalfolio.util.DecimalText
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Form state for the Add/Edit screen. Quantity and amount stay raw text while
 * typing; parsing happens on save and for the live per-unit helper.
 */
data class AddEditUiState(
    val isEdit: Boolean = false,
    val type: TxType = TxType.BUY,
    val metal: Metal = Metal.GOLD,
    val purity: GoldPurity? = GoldPurity.K24,
    val quantityText: String = "",
    val amountText: String = "",
    val date: LocalDate,
    val note: String = "",
    val errors: List<ValidationError> = emptyList(),
    /** Held quantity in the candidate bucket; set when a SELL is rejected. */
    val heldInBucket: Double? = null,
    /** True once saved or deleted - the screen should navigate back. */
    val done: Boolean = false,
) {
    /** Live derived ₹/unit while typing; null until both fields parse positive. */
    val perUnitPrice: Double?
        get() {
            val qty = quantityText.toDoubleOrNull() ?: return null
            val amount = amountText.toDoubleOrNull() ?: return null
            return if (qty > 0 && amount > 0) amount / qty else null
        }
}

class AddEditTransactionViewModel(
    private val repository: PortfolioRepository,
    private val txId: Long,
    private val todayProvider: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddEditUiState(date = todayProvider()))
    val uiState: StateFlow<AddEditUiState> = _uiState.asStateFlow()

    init {
        if (txId > 0) loadExisting()
    }

    private fun loadExisting() {
        viewModelScope.launch {
            val tx = repository.getTransaction(txId) ?: return@launch
            _uiState.update {
                it.copy(
                    isEdit = true,
                    type = tx.type,
                    metal = tx.metal,
                    purity = tx.purity,
                    // Editable text, not Double.toString - "10", never "10.0".
                    quantityText = DecimalText.editText(tx.quantity),
                    amountText = DecimalText.editText(tx.amountInr),
                    date = tx.date,
                    note = tx.note.orEmpty(),
                )
            }
        }
    }

    fun onTypeChange(type: TxType) = _uiState.update { it.copy(type = type) }

    fun onMetalChange(metal: Metal) = _uiState.update {
        it.copy(
            metal = metal,
            // Gold needs a purity (restore a default); other metals must not carry one.
            purity = if (metal == Metal.GOLD) it.purity ?: GoldPurity.K24 else null,
        )
    }

    fun onPurityChange(purity: GoldPurity) = _uiState.update { it.copy(purity = purity) }

    fun onQuantityChange(text: String) = _uiState.update { it.copy(quantityText = text) }

    fun onAmountChange(text: String) = _uiState.update { it.copy(amountText = text) }

    fun onDateChange(date: LocalDate) = _uiState.update { it.copy(date = date) }

    fun onNoteChange(text: String) = _uiState.update { it.copy(note = text) }

    /** Validates and persists; sets [AddEditUiState.done] on success. */
    fun save() {
        viewModelScope.launch {
            val s = _uiState.value
            val candidate = Transaction(
                id = if (txId > 0) txId else 0,
                metal = s.metal,
                purity = s.purity,
                type = s.type,
                // Unparseable input becomes 0.0, which the validator rejects
                // as QUANTITY/AMOUNT_MUST_BE_POSITIVE - one error path.
                quantity = s.quantityText.toDoubleOrNull() ?: 0.0,
                amountInr = s.amountText.toDoubleOrNull() ?: 0.0,
                date = s.date,
                note = s.note.trim().ifEmpty { null },
            )
            val all = repository.getAllTransactions()
            val errors = TransactionValidator.validate(candidate, all)
            if (errors.isEmpty()) {
                repository.saveTransaction(candidate)
                _uiState.update { it.copy(errors = emptyList(), heldInBucket = null, done = true) }
            } else {
                val held = if (ValidationError.SELL_EXCEEDS_HOLDINGS in errors) {
                    heldInBucket(candidate, all)
                } else {
                    null
                }
                _uiState.update { it.copy(errors = errors, heldInBucket = held) }
            }
        }
    }

    /** Edit mode only: removes the transaction and signals done. */
    fun delete() {
        if (txId <= 0) return
        viewModelScope.launch {
            repository.deleteTransaction(txId)
            _uiState.update { it.copy(done = true) }
        }
    }

    private fun heldInBucket(candidate: Transaction, all: List<Transaction>): Double =
        all.asSequence()
            .filter { it.id != candidate.id }
            .filter { it.bucket == candidate.bucket }
            .sumOf { if (it.type == TxType.BUY) it.quantity else -it.quantity }

    companion object {
        fun factory(repository: PortfolioRepository, txId: Long) = viewModelFactory {
            initializer { AddEditTransactionViewModel(repository, txId) }
        }
    }
}
