package com.sagar.metalfolio.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.domain.model.Metal
import com.sagar.metalfolio.domain.model.Transaction
import com.sagar.metalfolio.domain.model.TxType
import com.sagar.metalfolio.util.InrFormat
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.horizontalScroll

private val dateFormat = DateTimeFormatter.ofPattern("dd MMM yyyy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    repository: PortfolioRepository,
    onEditTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.factory(repository))
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("History") }) },
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            // Filters: metal + type, independently toggleable.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Metal.entries.forEach { metal ->
                    FilterChip(
                        selected = state.filterMetal == metal,
                        onClick = {
                            viewModel.setMetalFilter(if (state.filterMetal == metal) null else metal)
                        },
                        label = { Text(metal.displayName) },
                    )
                }
                TxType.entries.forEach { type ->
                    FilterChip(
                        selected = state.filterType == type,
                        onClick = {
                            viewModel.setTypeFilter(if (state.filterType == type) null else type)
                        },
                        label = { Text(type.displayName) },
                    )
                }
            }

            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                state.items.isEmpty() -> com.sagar.metalfolio.ui.components.EmptyState(
                    icon = Icons.AutoMirrored.Filled.List,
                    title = if (state.filterMetal == null && state.filterType == null) {
                        "No transactions yet"
                    } else {
                        "Nothing matches these filters"
                    },
                    caption = if (state.filterMetal == null && state.filterType == null) {
                        "Add your first purchase from the Dashboard's + button."
                    } else {
                        "Clear a filter chip above to see more."
                    },
                )

                else -> LazyColumn {
                    items(state.items, key = { it.id }) { tx ->
                        TransactionRow(tx, onClick = { onEditTransaction(tx.id) })
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionRow(tx: Transaction, onClick: () -> Unit) {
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
            Text("${tx.type.displayName} ${formatQuantity(tx.quantity)} ${tx.metal.unitLabel} · ${tx.bucket.displayName}")
        },
        supportingContent = {
            val note = tx.note?.takeIf { it.isNotBlank() }
            Text(tx.date.format(dateFormat) + if (note != null) " · $note" else "")
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = InrFormat.format(tx.amountInr),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "${InrFormat.format(tx.pricePerUnit, 2)}/${tx.metal.unitLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

private fun formatQuantity(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else "%.3f".format(value)
