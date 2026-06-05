package com.sagar.metalfolio.data.price

import com.sagar.metalfolio.domain.model.Bucket
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Mapping contract of [GoldApiPriceProvider] against a fake [GoldApiService].
 *
 * Fixture numbers follow the goldapi.io documented response shape:
 * XAU carries per-karat gram prices; XAG reuses `price_gram_24k` for the plain
 * silver gram price. Timestamps are epoch SECONDS (the provider converts).
 */
class GoldApiPriceProviderTest {

    // ----- fixtures -----------------------------------------------------

    private fun xauResponse(
        gram24: Double? = 7500.0,
        gram22: Double? = 6875.0,
        gram18: Double? = 5625.0,
        timestamp: Long = 1_780_000_000L,
    ) = GoldApiResponse(
        metal = "XAU",
        currency = "INR",
        timestamp = timestamp,
        price = 233_280.0,
        priceGram24k = gram24,
        priceGram22k = gram22,
        priceGram18k = gram18,
    )

    private fun xagResponse(
        gram: Double? = 95.5,
        timestamp: Long = 1_780_000_100L,
    ) = GoldApiResponse(
        metal = "XAG",
        currency = "INR",
        timestamp = timestamp,
        price = 2_970.0,
        priceGram24k = gram,
    )

    /** Fake keyed by symbol; records every (symbol, currency) request. */
    private class FakeGoldApiService(
        private val bySymbol: Map<String, () -> GoldApiResponse>,
    ) : GoldApiService {
        val requests = mutableListOf<Pair<String, String>>()

        override suspend fun latestPrice(symbol: String, currency: String): GoldApiResponse {
            requests += symbol to currency
            return bySymbol.getValue(symbol).invoke()
        }
    }

    private fun provider(
        xau: () -> GoldApiResponse = { xauResponse() },
        xag: () -> GoldApiResponse = { xagResponse() },
    ) = GoldApiPriceProvider(FakeGoldApiService(mapOf("XAU" to xau, "XAG" to xag)))

    // ----- happy path ----------------------------------------------------

    @Test
    fun `maps gold karat gram prices and silver gram price verbatim`() = runTest {
        val result = provider().fetchPrices()

        val fetched = result.getOrThrow()
        assertEquals(7500.0, fetched.pricesInrPerUnit.getValue(Bucket.GOLD_K24), 0.0)
        assertEquals(6875.0, fetched.pricesInrPerUnit.getValue(Bucket.GOLD_K22), 0.0)
        assertEquals(5625.0, fetched.pricesInrPerUnit.getValue(Bucket.GOLD_K18), 0.0)
        assertEquals(95.5, fetched.pricesInrPerUnit.getValue(Bucket.SILVER), 0.0)
        // Diamond is manually valued - it must never come from the API.
        assertFalse(fetched.pricesInrPerUnit.containsKey(Bucket.DIAMOND))
        assertEquals(4, fetched.pricesInrPerUnit.size)
    }

    @Test
    fun `asOfMillis is the older response timestamp converted to millis`() = runTest {
        val result = provider(
            xau = { xauResponse(timestamp = 1_780_000_000L) },
            xag = { xagResponse(timestamp = 1_780_000_100L) },
        ).fetchPrices()

        // Data is only as fresh as the OLDEST of the two quotes; API reports seconds.
        assertEquals(1_780_000_000_000L, result.getOrThrow().asOfMillis)
    }

    @Test
    fun `requests exactly XAU and XAG in INR`() = runTest {
        val service = FakeGoldApiService(
            mapOf("XAU" to { xauResponse() }, "XAG" to { xagResponse() }),
        )

        GoldApiPriceProvider(service).fetchPrices().getOrThrow()

        assertEquals(listOf("XAU" to "INR", "XAG" to "INR"), service.requests)
    }

    // ----- failure paths (must never throw) -------------------------------

    @Test
    fun `missing gold karat field is a failure result`() = runTest {
        val result = provider(xau = { xauResponse(gram22 = null) }).fetchPrices()

        assertTrue(result.isFailure)
        assertTrue(
            "failure should name the missing field",
            result.exceptionOrNull()!!.message!!.contains("price_gram_22k"),
        )
    }

    @Test
    fun `missing silver gram price is a failure result`() = runTest {
        val result = provider(xag = { xagResponse(gram = null) }).fetchPrices()

        assertTrue(result.isFailure)
        // Silver arrives in the API's price_gram_24k field (name reused by goldapi).
        assertTrue(
            "failure should name the missing field",
            result.exceptionOrNull()!!.message!!.contains("price_gram_24k"),
        )
    }

    @Test
    fun `service exception travels inside the result`() = runTest {
        val result = provider(xau = { throw IOException("network down") }).fetchPrices()

        assertTrue(result.isFailure)
        assertEquals("network down", result.exceptionOrNull()!!.message)
    }

    @Test
    fun `cancellation is rethrown not swallowed`() = runTest {
        val cancelling = provider(xau = { throw CancellationException("scope cancelled") })

        try {
            cancelling.fetchPrices()
            fail("expected CancellationException to propagate")
        } catch (e: CancellationException) {
            assertEquals("scope cancelled", e.message)
        }
    }
}
