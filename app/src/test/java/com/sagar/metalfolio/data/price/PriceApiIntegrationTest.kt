package com.sagar.metalfolio.data.price

import com.sagar.metalfolio.domain.model.Bucket
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * End-to-end wiring test: real Retrofit + real kotlinx-serialization Json +
 * real OkHttp interceptor against a [MockWebServer].
 *
 * This is what the fake-service unit tests CANNOT catch: a `@SerialName`
 * typo, a missing `ignoreUnknownKeys`, a bad converter registration, or the
 * auth header not being attached. Payloads mirror the goldapi.io documented
 * response, including the many fields the app deliberately ignores.
 */
class PriceApiIntegrationTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private fun providerAgainstServer(apiKey: String = "test-key-123") =
        GoldApiPriceProvider(
            PriceApiFactory.createService(
                apiKey = apiKey,
                baseUrl = server.url("/").toString(),
            ),
        )

    private fun jsonResponse(body: String) = MockResponse.Builder()
        .code(200)
        .addHeader("Content-Type", "application/json")
        .body(body)
        .build()

    // Full documented goldapi.io shape - everything except the mapped fields
    // must be ignored by the parser (ignoreUnknownKeys).
    private val xauBody = """
        {
          "timestamp": 1780000000,
          "metal": "XAU",
          "currency": "INR",
          "exchange": "FOREXCOM",
          "symbol": "FOREXCOM:XAUINR",
          "prev_close_price": 232000.5,
          "open_price": 232500.0,
          "low_price": 231800.0,
          "high_price": 233900.0,
          "open_time": 1779990000,
          "price": 233280.0,
          "ch": 1279.5,
          "chp": 0.55,
          "ask": 233300.0,
          "bid": 233260.0,
          "price_gram_24k": 7500.0,
          "price_gram_22k": 6875.0,
          "price_gram_21k": 6562.5,
          "price_gram_20k": 6250.0,
          "price_gram_18k": 5625.0,
          "price_gram_16k": 5000.0,
          "price_gram_14k": 4375.0,
          "price_gram_10k": 3125.0
        }
    """.trimIndent()

    private val xagBody = """
        {
          "timestamp": 1780000100,
          "metal": "XAG",
          "currency": "INR",
          "exchange": "FOREXCOM",
          "symbol": "FOREXCOM:XAGINR",
          "prev_close_price": 2960.0,
          "open_price": 2962.0,
          "low_price": 2955.0,
          "high_price": 2975.0,
          "open_time": 1779990000,
          "price": 2970.0,
          "ch": 10.0,
          "chp": 0.34,
          "ask": 2971.0,
          "bid": 2969.0,
          "price_gram_24k": 95.5
        }
    """.trimIndent()

    @Test
    fun `parses real goldapi payloads ignoring unknown fields`() = runTest {
        server.enqueue(jsonResponse(xauBody))
        server.enqueue(jsonResponse(xagBody))

        val fetched = providerAgainstServer().fetchPrices().getOrThrow()

        assertEquals(7500.0, fetched.pricesInrPerUnit.getValue(Bucket.GOLD_K24), 0.0)
        assertEquals(6875.0, fetched.pricesInrPerUnit.getValue(Bucket.GOLD_K22), 0.0)
        assertEquals(5625.0, fetched.pricesInrPerUnit.getValue(Bucket.GOLD_K18), 0.0)
        assertEquals(95.5, fetched.pricesInrPerUnit.getValue(Bucket.SILVER), 0.0)
        assertEquals(1_780_000_000_000L, fetched.asOfMillis)
    }

    @Test
    fun `sends auth header and hits the documented paths`() = runTest {
        server.enqueue(jsonResponse(xauBody))
        server.enqueue(jsonResponse(xagBody))

        providerAgainstServer(apiKey = "secret-token").fetchPrices().getOrThrow()

        val first = server.takeRequest()
        val second = server.takeRequest()
        assertEquals("/api/XAU/INR", first.url.encodedPath)
        assertEquals("/api/XAG/INR", second.url.encodedPath)
        assertEquals("secret-token", first.headers["x-access-token"])
        assertEquals("secret-token", second.headers["x-access-token"])
    }

    @Test
    fun `http error becomes failure result not exception`() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .code(403)
                .addHeader("Content-Type", "application/json")
                .body("""{"error":"Invalid API Key"}""")
                .build(),
        )

        val result = providerAgainstServer().fetchPrices()

        assertTrue(result.isFailure)
    }

    @Test
    fun `garbage body becomes failure result not exception`() = runTest {
        server.enqueue(jsonResponse("<html>not json</html>"))

        val result = providerAgainstServer().fetchPrices()

        assertTrue(result.isFailure)
    }
}
