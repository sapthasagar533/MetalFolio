package com.sagar.metalfolio.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.sagar.metalfolio.ui.components.EmptyState
import com.sagar.metalfolio.ui.theme.LossRed
import com.sagar.metalfolio.ui.theme.LossRedDark
import com.sagar.metalfolio.ui.theme.ProfitGreen
import com.sagar.metalfolio.ui.theme.ProfitGreenDark
import com.sagar.metalfolio.util.InrFormat
import com.sagar.metalfolio.util.RelativeTime

private const val EPS = 1e-9

/**
 * Phase 4 dashboard: price freshness, hero totals, allocation bar and
 * per-bucket holdings. Hero P/L is TOTAL economic P/L (realized + unrealized,
 * `value - netInvested`); the per-holding rows show unrealized only, so the
 * hero is deliberately not the sum of the rows once sells exist.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    repository: PortfolioRepository,
    onOpenDetail: (Bucket) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.factory(repository))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.userMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("MetalFolio") },
                actions = {
                    if (state.refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .size(24.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        IconButton(onClick = viewModel::manualRefresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh prices")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val active = state.snapshot.holdings.filter { it.netQuantity > EPS }
        when {
            state.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            active.isEmpty() -> EmptyState(
                icon = Icons.Filled.Home,
                title = "Nothing in the vault yet",
                caption = "Add your first purchase with the + button.",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            )

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { FreshnessLine(state) }
                item { HeroCard(state) }
                if (state.snapshot.totalCurrentValue > EPS) {
                    item { AllocationCard(active) }
                }
                item {
                    Text(
                        "Holdings",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(active, key = { it.bucket.name }) { holding ->
                    HoldingRow(holding, state, onClick = { onOpenDetail(holding.bucket) })
                    HorizontalDivider()
                }
            }
        }
    }
}

// ----- pieces ---------------------------------------------------------------

@Composable
private fun FreshnessLine(state: DashboardUiState) {
    val now = remember { System.currentTimeMillis() }
    Column {
        Text(
            text = state.lastSuccessMillis?.let {
                "Prices updated ${RelativeTime.agoLabel(now, it)}"
            } ?: "Prices not fetched yet",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.lastError?.let {
            Text(
                text = "Last refresh failed: $it",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun HeroCard(state: DashboardUiState) {
    val snapshot = state.snapshot
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                "Portfolio value",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                InrFormat.format(snapshot.totalCurrentValue),
                style = MaterialTheme.typography.headlineLarge,
            )
            if (snapshot.hasMissingPrices) {
                Text(
                    "Partial - some holdings have no price yet",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        "Invested",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        InrFormat.format(snapshot.netInvested),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "Overall P/L",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val pl = snapshot.overallPl
                    if (pl != null) {
                        val percent = snapshot.overallPlPercent
                        Text(
                            text = signedInr(pl) +
                                (percent?.let { " (%.1f%%)".format(it) } ?: ""),
                            style = MaterialTheme.typography.titleMedium,
                            color = plColor(pl),
                        )
                    } else {
                        Text(
                            "needs prices",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllocationCard(active: List<Holding>) {
    val priced = active.filter { (it.currentValue ?: 0.0) > EPS }
    if (priced.isEmpty()) return
    val total = priced.sumOf { it.currentValue!! }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                "Allocation",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(12.dp),
            ) {
                priced.forEach { holding ->
                    Box(
                        modifier = Modifier
                            .weight(holding.currentValue!!.toFloat())
                            .fillMaxSize()
                            .padding(horizontal = 1.dp)
                            .background(bucketColor(holding.bucket), RoundedCornerShape(2.dp)),
                    )
                }
            }
            Column(modifier = Modifier.padding(top = 12.dp)) {
                priced.forEach { holding ->
                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(bucketColor(holding.bucket), CircleShape),
                        )
                        Text(
                            text = "${holding.bucket.displayName} · " +
                                "%.1f%%".format(holding.currentValue!! / total * 100),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HoldingRow(holding: Holding, state: DashboardUiState, onClick: () -> Unit) {
    val price = state.prices[holding.bucket]
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(holding.bucket.displayName) },
        supportingContent = {
            val unit = holding.bucket.unitLabel
            val avg = holding.avgCostPerUnit?.let { "avg ${InrFormat.format(it, 2)}/$unit" }
            val now = price?.let {
                "now ${InrFormat.format(it.pricePerUnit, 2)}/$unit" +
                    if (it.source == PriceSource.MANUAL) " · manual" else ""
            }
            Text(
                listOfNotNull("${formatQuantity(holding.netQuantity)} $unit", avg, now)
                    .joinToString(" · "),
            )
        },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                if (holding.currentValue != null) {
                    Text(
                        InrFormat.format(holding.currentValue),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    holding.unrealizedPl?.let {
                        Text(
                            text = signedInr(it),
                            style = MaterialTheme.typography.bodySmall,
                            color = plColor(it),
                        )
                    }
                } else {
                    Text(
                        "no price",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

// ----- helpers ---------------------------------------------------------------

private fun signedInr(value: Double): String =
    if (value >= 0) "+${InrFormat.format(value)}" else InrFormat.format(value)

@Composable
private fun plColor(value: Double): Color = if (isSystemInDarkTheme()) {
    if (value >= 0) ProfitGreenDark else LossRedDark
} else {
    if (value >= 0) ProfitGreen else LossRed
}

private fun bucketColor(bucket: Bucket): Color = when (bucket) {
    Bucket.GOLD_K24 -> Color(0xFFD4A017)
    Bucket.GOLD_K22 -> Color(0xFFE3BA4D)
    Bucket.GOLD_K18 -> Color(0xFFF0D488)
    Bucket.SILVER -> Color(0xFF9EA7AD)
    Bucket.DIAMOND -> Color(0xFF7FB3D5)
}

private fun formatQuantity(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else "%.3f".format(value)
