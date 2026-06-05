package com.sagar.metalfolio.ui.dashboard

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sagar.metalfolio.ui.components.EmptyState

/**
 * Phase 2 placeholder. The real dashboard (hero total, P/L, allocation donut,
 * price refresh) lands in Phase 4.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("MetalFolio") }) },
    ) { padding ->
        EmptyState(
            icon = Icons.Filled.Home,
            title = "Portfolio dashboard arrives in Phase 4",
            caption = "Add transactions with the + button and browse them in the History tab.",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        )
    }
}
