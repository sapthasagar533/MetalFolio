package com.sagar.metalfolio.ui.nav

import kotlinx.serialization.Serializable

/** Type-safe navigation routes (Navigation Compose + kotlinx-serialization). */

@Serializable
data object DashboardRoute

@Serializable
data object HistoryRoute

@Serializable
data object SettingsRoute

/** [txId] 0 = new transaction; > 0 = edit that transaction. */
@Serializable
data class TransactionFormRoute(val txId: Long = 0)

/** Drill-down for one valuation bucket; [bucket] is a [Bucket] enum name. */
@Serializable
data class BucketDetailRoute(val bucket: String)
