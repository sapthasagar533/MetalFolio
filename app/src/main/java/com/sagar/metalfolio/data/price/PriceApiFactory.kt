package com.sagar.metalfolio.data.price

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Builds the Retrofit-backed [GoldApiService].
 *
 * `baseUrl` is overridable so tests can point the real stack at a local
 * MockWebServer; production callers use the default.
 */
object PriceApiFactory {

    fun createService(
        apiKey: String,
        baseUrl: String = "https://www.goldapi.io/",
        debugLogging: Boolean = false,
    ): GoldApiService {
        // goldapi returns far more fields than the app maps (per-karat ladder,
        // OHLC, bid/ask) - unknown keys must never break parsing.
        val json = Json { ignoreUnknownKeys = true }

        val client = OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(apiKey))
            .apply {
                if (debugLogging) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BODY
                            redactHeader("x-access-token") // never log the API key
                        },
                    )
                }
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GoldApiService::class.java)
    }
}
