package com.sagar.metalfolio

import com.sagar.metalfolio.data.price.GoldApiResponse
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Phase 0 walking-skeleton test: proves JVM unit tests run and that the
 * kotlinx-serialization compiler plugin is wired (a @Serializable class
 * round-trips real goldapi.io-shaped JSON).
 */
class SmokeTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `goldapi response parses per-karat gram prices and ignores unknown fields`() {
        val sample = """
            {
              "metal": "XAU",
              "currency": "INR",
              "timestamp": 1749100000,
              "price": 201450.5,
              "price_gram_24k": 6477.21,
              "price_gram_22k": 5937.44,
              "price_gram_18k": 4857.91,
              "ch": 12.3,
              "exchange": "FOREXCOM"
            }
        """.trimIndent()

        val parsed = json.decodeFromString(GoldApiResponse.serializer(), sample)

        assertEquals("XAU", parsed.metal)
        assertEquals("INR", parsed.currency)
        assertEquals(1749100000L, parsed.timestamp)
        assertEquals(6477.21, parsed.priceGram24k!!, 1e-9)
        assertEquals(5937.44, parsed.priceGram22k!!, 1e-9)
        assertEquals(4857.91, parsed.priceGram18k!!, 1e-9)
    }
}
