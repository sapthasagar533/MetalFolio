package com.sagar.metalfolio.ui.transaction

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.domain.ValidationError
import com.sagar.metalfolio.domain.model.GoldPurity
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.TxType
import com.sagar.metalfolio.util.InrFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val dateFormat = DateTimeFormatter.ofPattern("dd MMM yyyy")
private const val DAY_MILLIS = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTransactionScreen(
    repository: PortfolioRepository,
    txId: Long,
    onNavigateBack: () -> Unit,
) {
    val viewModel: AddEditTransactionViewModel = viewModel(
        factory = AddEditTransactionViewModel.factory(repository, txId),
        key = "transaction-$txId",
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.done) {
        if (state.done) onNavigateBack()
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val unitLabel = state.metal.unitLabel

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isEdit) "Edit transaction" else "Add transaction") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.isEdit) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete transaction")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // BUY / SELL
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                TxType.entries.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = state.type == type,
                        onClick = { viewModel.onTypeChange(type) },
                        shape = SegmentedButtonDefaults.itemShape(index, TxType.entries.size),
                    ) { Text(type.displayName) }
                }
            }

            // Metal
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                Metal.entries.forEachIndexed { index, metal ->
                    SegmentedButton(
                        selected = state.metal == metal,
                        onClick = { viewModel.onMetalChange(metal) },
                        shape = SegmentedButtonDefaults.itemShape(index, Metal.entries.size),
                    ) { Text(metal.displayName) }
                }
            }

            // Purity (gold only)
            AnimatedVisibility(visible = state.metal == Metal.GOLD) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    GoldPurity.entries.forEachIndexed { index, purity ->
                        SegmentedButton(
                            selected = state.purity == purity,
                            onClick = { viewModel.onPurityChange(purity) },
                            shape = SegmentedButtonDefaults.itemShape(index, GoldPurity.entries.size),
                        ) { Text(purity.displayName) }
                    }
                }
            }

            OutlinedTextField(
                value = state.quantityText,
                onValueChange = viewModel::onQuantityChange,
                label = { Text("Quantity") },
                suffix = { Text(unitLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = ValidationError.QUANTITY_MUST_BE_POSITIVE in state.errors,
                supportingText = errorTextFor(state, ValidationError.QUANTITY_MUST_BE_POSITIVE),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = state.amountText,
                onValueChange = viewModel::onAmountChange,
                label = { Text("Total amount") },
                prefix = { Text("₹") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                isError = ValidationError.AMOUNT_MUST_BE_POSITIVE in state.errors,
                supportingText = errorTextFor(state, ValidationError.AMOUNT_MUST_BE_POSITIVE)
                    ?: state.perUnitPrice?.let {
                        { Text("≈ ${InrFormat.format(it, 2)} / $unitLabel") }
                    },
                modifier = Modifier.fillMaxWidth(),
            )

            // Date (read-only field, opens the picker)
            Box {
                OutlinedTextField(
                    value = state.date.format(dateFormat),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Date") },
                    trailingIcon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { showDatePicker = true },
                )
            }

            OutlinedTextField(
                value = state.note,
                onValueChange = viewModel::onNoteChange,
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )

            if (ValidationError.SELL_EXCEEDS_HOLDINGS in state.errors) {
                val held = state.heldInBucket ?: 0.0
                Text(
                    text = "Cannot sell ${state.quantityText} $unitLabel - you hold only " +
                        "${formatQuantity(held)} $unitLabel in this bucket.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (ValidationError.PURITY_REQUIRED_FOR_GOLD in state.errors) {
                Text(
                    text = "Choose a purity for gold.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Button(
                onClick = viewModel::save,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.isEdit) "Save changes" else "Save")
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.date.toEpochDay() * DAY_MILLIS,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            viewModel.onDateChange(LocalDate.ofEpochDay(millis / DAY_MILLIS))
                        }
                        showDatePicker = false
                    },
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete this transaction?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.delete()
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

/** Supporting error text for a field, or null so a helper can take the slot. */
private fun errorTextFor(
    state: AddEditUiState,
    error: ValidationError,
): (@Composable () -> Unit)? =
    if (error in state.errors) {
        {
            Text(
                when (error) {
                    ValidationError.QUANTITY_MUST_BE_POSITIVE -> "Enter a quantity greater than zero"
                    ValidationError.AMOUNT_MUST_BE_POSITIVE -> "Enter an amount greater than zero"
                    else -> ""
                },
            )
        }
    } else {
        null
    }

private fun formatQuantity(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else "%.3f".format(value)
