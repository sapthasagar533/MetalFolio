package com.sagar.metalfolio.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.domain.model.Holding
import com.sagar.metalfolio.domain.model.PriceSource
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import com.sagar.metalfolio.ui.components.EmptyState
import com.sagar.metalfolio.ui.theme.LossRed
import com.sagar.metalfolio.ui.theme.LossRedDark
import com.sagar.metalfolio.ui.theme.ProfitGreen
import com.sagar.metalfolio.ui.theme.ProfitGreenDark
import com.sagar.metalfolio.util.InrFormat
import java.time.format.DateTimeFormatter

private val dateFormat = DateTimeFormatter.ofPattern("dd MMM yyyy")

/** Drill-down for one bucket: position summary plus its transactions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BucketDetailScreen(
    repository: PortfolioRepository,
    bucket: Bucket,
    onEditTransaction: (Long) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: BucketDetailViewModel =
        viewModel(factory = BucketDetailViewModel.factory(repository, bucket))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(bucket.displayName) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> Unit // first DB emission lands within a frame

            state.transactions.isEmpty() -> EmptyState(
                icon = Icons.AutoMirrored.Filled.List,
                title = "No ${bucket.displayName} transactions",
                caption = "Buys and sells for this bucket will show up here.",
                modifier = Modifier.padding(padding),
            )

            else -> LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.holding?.let { holding ->
                    item { SummaryCard(holding, state) }
                }
                item {
                    Text("Transactions", style = MaterialTheme.typography.titleMedium)
                }
                items(state.transactions, key = { it.id }) { tx ->
                    DetailTransactionRow(tx, onClick = { onEditTransaction(tx.id) })
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(holding: Holding, state: BucketDetailUiState) {
    val unit = holding.bucket.unitLabel
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SummaryRow("Held", "${formatQuantity(holding.netQuantity)} $unit")
            holding.avgCostPerUnit?.let {
                SummaryRow("Avg cost", "${InrFormat.format(it, 2)}/$unit")
            }
            state.price?.let {
                SummaryRow(
                    "Current price",
                    "${InrFormat.format(it.pricePerUnit, 2)}/$unit" +
                        if (it.source == PriceSource.MANUAL) " · manual" else " · live",
                )
            }
            holding.currentValue?.let { SummaryRow("Value", InrFormat.format(it)) }
            SummaryRow("Net invested", InrFormat.format(holding.netInvested))
            holding.unrealizedPl?.let {
                SummaryRow("Unrealized P/L", signedInr(it), plColor(it))
            }
            holding.realizedPl?.let {
                SummaryRow("Realized P/L", signedInr(it), plColor(it))
            }
            Text(
                text = "P/L uses the lifetime average cost of all buys (v1 simplification).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, valueColor: Color? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun DetailTransactionRow(tx: Transaction, onClick: () -> Unit) {
    val isBuy = tx.type == TxType.BUY
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            Icon(
                imageVector = if (isBuy) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowUp,
                contentDescription = tx.type.displayName,
                tint = if (isBuy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            )
        },
        headlineContent = {
            Text("${tx.type.displayName} ${formatQuantity(tx.quantity)} ${tx.metal.unitLabel}")
        },
        supportingContent = { Text(tx.date.format(dateFormat)) },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(InrFormat.format(tx.amountInr), style = MaterialTheme.typography.titleSmall)
                Text(
                    "${InrFormat.format(tx.pricePerUnit, 2)}/${tx.metal.unitLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

private fun signedInr(value: Double): String =
    if (value >= 0) "+${InrFormat.format(value)}" else InrFormat.format(value)

@Composable
private fun plColor(value: Double): Color = if (isSystemInDarkTheme()) {
    if (value >= 0) ProfitGreenDark else LossRedDark
} else {
    if (value >= 0) ProfitGreen else LossRed
}

private fun formatQuantity(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else "%.3f".format(value)
