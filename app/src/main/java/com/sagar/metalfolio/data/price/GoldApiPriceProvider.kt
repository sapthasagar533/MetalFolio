package com.sagar.metalfolio.data.price

import com.sagar.metalfolio.domain.model.Bucket
import kotlinx.coroutines.CancellationException

/**
 * Live spot prices from goldapi.io. One refresh = two requests (XAU + XAG).
 *
 * Gram prices are taken verbatim from the response - per-karat scaling is the
 * API's job, never recomputed here. Silver's gram price arrives in the API's
 * `price_gram_24k` field (the field name is reused; see [GoldApiResponse]).
 *
 * Never throws (except cancellation): network errors, non-2xx responses and
 * malformed payloads all travel inside the [Result], so the repository can
 * fall back to cached prices.
 */
class GoldApiPriceProvider(
    private val service: GoldApiService,
) : PriceProvider {

    override suspend fun fetchPrices(): Result<FetchedPrices> = try {
        val xau = service.latestPrice(SYMBOL_GOLD, CURRENCY)
        val xag = service.latestPrice(SYMBOL_SILVER, CURRENCY)
        Result.success(
            FetchedPrices(
                pricesInrPerUnit = mapOf(
                    Bucket.GOLD_K24 to xau.priceGram24k.orMissing("XAU", "price_gram_24k"),
                    Bucket.GOLD_K22 to xau.priceGram22k.orMissing("XAU", "price_gram_22k"),
                    Bucket.GOLD_K18 to xau.priceGram18k.orMissing("XAU", "price_gram_18k"),
                    Bucket.SILVER to xag.priceGram24k.orMissing("XAG", "price_gram_24k"),
                ),
                // Data is only as fresh as the OLDER of the two quotes; the API
                // reports epoch seconds, the app stores millis.
                asOfMillis = minOf(xau.timestamp, xag.timestamp) * 1000L,
            ),
        )
    } catch (e: CancellationException) {
        throw e // never swallow cancellation - structured concurrency must win
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun Double?.orMissing(symbol: String, field: String): Double =
        this ?: throw IllegalStateException("goldapi $symbol response missing $field")

    private companion object {
        const val SYMBOL_GOLD = "XAU"
        const val SYMBOL_SILVER = "XAG"
        const val CURRENCY = "INR"
    }
}
