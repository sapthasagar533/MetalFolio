package com.sagar.metalfolio

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.sagar.metalfolio.data.PortfolioRepository
import com.sagar.metalfolio.data.db.AppDatabase
import com.sagar.metalfolio.data.price.GoldApiPriceProvider
import com.sagar.metalfolio.data.price.PriceApiFactory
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

    // BuildConfig is read only here (the DI boundary); everything below it
    // takes plain parameters. An empty key is safe: goldapi rejects the call,
    // the failure travels inside Result and the repository keeps cached prices.
    private val priceProvider: PriceProvider = GoldApiPriceProvider(
        PriceApiFactory.createService(
            apiKey = BuildConfig.GOLD_API_KEY,
            debugLogging = BuildConfig.DEBUG,
        ),
    )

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
