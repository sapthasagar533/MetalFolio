package com.sagar.metalfolio.data.price

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Path

/**
 * Response shape of goldapi.io `GET /api/{symbol}/{currency}`.
 *
 * Gold (XAU): the per-karat gram prices (`price_gram_24k/22k/18k`) are used
 * verbatim for purity-bucket valuation - karat scaling is never recomputed here.
 * Silver (XAG): the API reports the plain gram price in `price_gram_24k`
 * (purity grading does not apply to silver; the field name is reused by the API).
 */
@Serializable
data class GoldApiResponse(
    @SerialName("metal") val metal: String,
    @SerialName("currency") val currency: String,
    @SerialName("timestamp") val timestamp: Long,
    @SerialName("price") val price: Double? = null,
    @SerialName("price_gram_24k") val priceGram24k: Double? = null,
    @SerialName("price_gram_22k") val priceGram22k: Double? = null,
    @SerialName("price_gram_18k") val priceGram18k: Double? = null,
)

/**
 * The app's single external endpoint. The `x-access-token` auth header is
 * attached by an OkHttp interceptor (Phase 3), not per-call.
 */
interface GoldApiService {
    @GET("api/{symbol}/{currency}")
    suspend fun latestPrice(
        @Path("symbol") symbol: String,
        @Path("currency") currency: String,
    ): GoldApiResponse
}
