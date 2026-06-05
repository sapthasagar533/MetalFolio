package com.sagar.metalfolio

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.data.db.AppDatabase
import com.sagar.metalfolio.data.price.PriceProvider
import com.sagar.metalfolio.util.SystemTimeProvider

/**
 * Manual DI: the app is small enough that a hand-built container beats a DI
 * framework (no extra annotation processor, no version coupling). Everything
 * downstream takes constructor parameters and is unit-testable with fakes.
 */
class AppContainer(context: Context) {

    private val database: AppDatabase = Room.databaseBuilder(
        context,
        AppDatabase::class.java,
        "metalfolio.db",
    ).build()

    // Placeholder until Phase 3 wires GoldApiPriceProvider. Failing here is
    // safe: the repository treats it as "fetch failed, keep cache" and the
    // app continues on cached/manual prices.
    private val priceProvider = PriceProvider {
        Result.failure(IllegalStateException("Price API not wired yet (Phase 3)"))
    }

    val repository: PortfolioRepository = PortfolioRepository(
        transactionDao = database.transactionDao(),
        priceDao = database.priceDao(),
        fetchMetaDao = database.fetchMetaDao(),
        priceProvider = priceProvider,
        timeProvider = SystemTimeProvider,
    )
}

class MetalFolioApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
