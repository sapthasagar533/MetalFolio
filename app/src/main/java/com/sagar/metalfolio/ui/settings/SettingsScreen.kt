package com.sagar.metalfolio.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.sagar.metalfolio.ui.components.EmptyState

/**
 * Phase 2 placeholder. Real settings (manual price overrides incl. diamond
 * ₹/carat, price-source info, data reset, about) land in Phase 5.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Settings") }) },
    ) { padding ->
        EmptyState(
            icon = Icons.Filled.Settings,
            title = "Settings arrive in Phase 5",
            caption = "Manual price overrides, price-source info and data reset will live here.",
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        )
    }
}
