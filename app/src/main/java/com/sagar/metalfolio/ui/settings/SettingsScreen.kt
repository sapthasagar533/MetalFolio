package com.sagar.metalfolio.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.PriceSource
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.util.InrFormat
import com.sagar.metalfolio.util.RelativeTime

/**
 * Settings: manual price overrides per bucket (diamond's only price source),
 * price freshness info. Rows tap through to the bucket detail screen - the
 * only path to a fully sold-out bucket's realized P/L.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: PortfolioRepository,
    onOpenDetail: (Bucket) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(repository))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<Bucket?>(null) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Settings") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding)) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("Prices", style = MaterialTheme.typography.titleMedium)
                    val now = remember { System.currentTimeMillis() }
                    Text(
                        text = state.lastSuccessMillis?.let {
                            "Gold and silver fetched from goldapi.io · last ${RelativeTime.agoLabel(now, it)}"
                        } ?: "Gold and silver come from goldapi.io · nothing fetched yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "A manual price overrides the live one until cleared. " +
                            "Diamond has no live source - set its ₹/ct here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.rows, key = { it.bucket.name }) { row ->
                BucketPriceItem(
                    row = row,
                    onClick = { onOpenDetail(row.bucket) },
                    onEdit = { editing = row.bucket },
                    onClear = { viewModel.clearManualPrice(row.bucket) },
                )
                HorizontalDivider()
            }
            item {
                Text(
                    text = "MetalFolio 0.1.0 · all data stays on this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    editing?.let { bucket ->
        ManualPriceDialog(
            bucket = bucket,
            onConfirm = { text ->
                viewModel.setManualPrice(bucket, text)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun BucketPriceItem(
    row: BucketPriceRow,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onClear: () -> Unit,
) {
    val price = row.price
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(row.bucket.displayName) },
        supportingContent = {
            Text(
                when {
                    price == null -> "No price set"
                    price.source == PriceSource.MANUAL ->
                        "${InrFormat.format(price.pricePerUnit, 2)}/${row.bucket.unitLabel} · manual"
                    else ->
                        "${InrFormat.format(price.pricePerUnit, 2)}/${row.bucket.unitLabel} · live"
                },
            )
        },
        trailingContent = {
            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Set manual price")
                }
                if (price?.source == PriceSource.MANUAL) {
                    IconButton(onClick = onClear) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear manual price")
                    }
                }
            }
        },
    )
}

@Composable
private fun ManualPriceDialog(
    bucket: Bucket,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${bucket.displayName} manual price") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Price per ${bucket.unitLabel}") },
                prefix = { Text("₹") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
