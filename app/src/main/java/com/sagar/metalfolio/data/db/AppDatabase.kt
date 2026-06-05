package com.sagar.metalfolio.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Single source of truth. The app must be fully functional offline against
 * this database alone.
 *
 * exportSchema is off for v1; turn it on (with a schemas/ directory) before
 * the first schema migration ever ships.
 */
@Database(
    entities = [TransactionEntity::class, PriceEntity::class, FetchMetaEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun priceDao(): PriceDao
    abstract fun fetchMetaDao(): FetchMetaDao
}
