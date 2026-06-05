package com.sagar.metalfolio.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.sagar.metalfolio.MetalFolioApp
import com.sagar.metalfolio.domain.model.Bucket
import com.sagar.metalfolio.ui.dashboard.DashboardScreen
import com.sagar.metalfolio.ui.detail.BucketDetailScreen
import com.sagar.metalfolio.ui.history.HistoryScreen
import com.sagar.metalfolio.ui.nav.BucketDetailRoute
import com.sagar.metalfolio.ui.nav.DashboardRoute
import com.sagar.metalfolio.ui.nav.HistoryRoute
import com.sagar.metalfolio.ui.nav.SettingsRoute
import com.sagar.metalfolio.ui.nav.TransactionFormRoute
import com.sagar.metalfolio.ui.settings.SettingsScreen
import com.sagar.metalfolio.ui.transaction.AddEditTransactionScreen

private data class TopLevelDestination(
    val route: Any,
    val label: String,
    val icon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(DashboardRoute, "Dashboard", Icons.Filled.Home),
    TopLevelDestination(HistoryRoute, "History", Icons.AutoMirrored.Filled.List),
    TopLevelDestination(SettingsRoute, "Settings", Icons.Filled.Settings),
)

/** App shell: bottom navigation + NavHost + dashboard FAB. */
@Composable
fun AppRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    val isTopLevel = destination?.let { dest ->
        dest.hasRoute<DashboardRoute>() || dest.hasRoute<HistoryRoute>() || dest.hasRoute<SettingsRoute>()
    } ?: true
    val isDashboard = destination?.hasRoute<DashboardRoute>() ?: true

    val context = LocalContext.current
    val repository = remember {
        (context.applicationContext as MetalFolioApp).container.repository
    }

    Scaffold(
        bottomBar = {
            if (isTopLevel) {
                NavigationBar {
                    topLevelDestinations.forEach { dest ->
                        val selected = when (dest.route) {
                            DashboardRoute -> destination?.hasRoute<DashboardRoute>() ?: true
                            HistoryRoute -> destination?.hasRoute<HistoryRoute>() ?: false
                            else -> destination?.hasRoute<SettingsRoute>() ?: false
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(dest.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(dest.icon, contentDescription = dest.label) },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (isDashboard) {
                FloatingActionButton(onClick = { navController.navigate(TransactionFormRoute()) }) {
                    Icon(Icons.Filled.Add, contentDescription = "Add transaction")
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = DashboardRoute,
            modifier = Modifier.padding(padding),
        ) {
            composable<DashboardRoute> {
                DashboardScreen(
                    repository = repository,
                    onOpenDetail = { bucket -> navController.navigate(BucketDetailRoute(bucket.name)) },
                )
            }
            composable<HistoryRoute> {
                HistoryScreen(
                    repository = repository,
                    onEditTransaction = { id -> navController.navigate(TransactionFormRoute(id)) },
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    repository = repository,
                    onOpenDetail = { bucket -> navController.navigate(BucketDetailRoute(bucket.name)) },
                )
            }
            composable<TransactionFormRoute> { entry ->
                val route = entry.toRoute<TransactionFormRoute>()
                AddEditTransactionScreen(
                    repository = repository,
                    txId = route.txId,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<BucketDetailRoute> { entry ->
                val route = entry.toRoute<BucketDetailRoute>()
                BucketDetailScreen(
                    repository = repository,
                    bucket = Bucket.valueOf(route.bucket),
                    onEditTransaction = { id -> navController.navigate(TransactionFormRoute(id)) },
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }
}
