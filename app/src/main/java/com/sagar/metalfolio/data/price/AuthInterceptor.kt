package com.sagar.metalfolio.data.price

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Attaches the goldapi.io `x-access-token` header to every request.
 *
 * Takes the key as a plain constructor parameter so the BuildConfig read stays
 * at the [AppContainer] boundary and this class is trivially unit-testable.
 */
class AuthInterceptor(private val apiKey: String) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(
            chain.request().newBuilder()
                .header("x-access-token", apiKey)
                .build(),
        )
}
