# MetalFolio

A privacy-first Android app for tracking a personal precious-metals portfolio — gold, silver
and diamonds — valued in INR against live spot prices.

**Offline-first. All data stays on the device. No backend, no account, no analytics.**

## Download

[![Latest release](https://img.shields.io/github/v/release/sapthasagar533/MetalFolio)](https://github.com/sapthasagar533/MetalFolio/releases/latest)

**[⬇ Download MetalFolio-v0.1.0.apk](https://github.com/sapthasagar533/MetalFolio/releases/latest/download/MetalFolio-v0.1.0.apk)** — requires Android 8.0+

1. Download the APK on your phone and open it from your file manager
2. Allow "install from unknown sources" when prompted (the APK is self-signed,
   not from the Play Store — this prompt is expected)
3. Verify the download if you like: the SHA-256 checksum is listed in the
   [release notes](https://github.com/sapthasagar533/MetalFolio/releases/latest)

| Dashboard | Bucket detail | Settings |
|---|---|---|
| ![Dashboard](docs/screenshots/dashboard.png) | ![Bucket detail](docs/screenshots/bucket-detail.png) | ![Settings](docs/screenshots/settings.png) |

## Features

- **BUY / SELL transactions** with quantity, amount, date and notes; full history with
  metal/type filters and tap-to-edit
- **Five valuation buckets** — Gold 24K, Gold 22K, Gold 18K, Silver, Diamond. Each gold
  purity is its own holding and is never valued at another purity's rate
- **Live spot prices** for gold and silver from [goldapi.io](https://www.goldapi.io)
  (per-gram INR, used verbatim per karat); diamonds are manually valued (₹/carat)
- **Manual price overrides** for any bucket — useful for diamonds and offline use
- **Average-cost valuation** — portfolio value, invested amount, unrealized and realized
  P/L, allocation breakdown
- **Quota-aware fetching** — prices auto-refresh only when the cache is older than 24 hours;
  manual refresh is floored at 60 minutes. The app never blocks on the network
- Indian number formatting throughout (lakh/crore grouping)

## Architecture

MVVM with a thin manual DI container — no Hilt, no service locator magic.

```
Composable screen → ViewModel (StateFlow) → PortfolioRepository → Room DAOs
                                                  └→ PriceProvider (goldapi.io)
```

| Package | Responsibility |
|---|---|
| `domain/` | Pure Kotlin: models + `PortfolioCalculator` (valuation engine, unit-tested) |
| `data/db/` | Room — `transactions`, `prices`, `fetch_meta`; single source of truth |
| `data/price/` | `PriceProvider` interface + `GoldApiPriceProvider` (swappable source) |
| `ui/` | Jetpack Compose + Material 3, one package per screen |

**Tech stack:** Kotlin, Jetpack Compose (Material 3), Room, Retrofit + kotlinx.serialization,
OkHttp, coroutines/Flow. AGP 9, JDK 17, minSdk 26, targetSdk 36.

**Tests:** 96 JVM unit tests — the valuation engine is covered with worked numeric examples,
and the price layer is integration-tested against MockWebServer with real Retrofit/JSON wiring.

## Building from source

Prerequisites: JDK 17, Android SDK (API 36).

1. Clone the repo and create `local.properties` in the project root:

   ```properties
   sdk.dir=/path/to/android/sdk
   # Free key from https://www.goldapi.io (100 requests/month is plenty)
   GOLD_API_KEY=your-goldapi-key
   ```

2. Build and test:

   ```bash
   ./gradlew testDebugUnitTest   # JVM unit tests
   ./gradlew assembleDebug       # debug APK
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

3. (Optional) Release builds are signed with a personal keystore referenced from
   `local.properties` — without these properties the release build is unsigned:

   ```properties
   RELEASE_STORE_FILE=keystore/your-release.jks
   RELEASE_STORE_PASSWORD=...
   RELEASE_KEY_ALIAS=...
   RELEASE_KEY_PASSWORD=...
   ```

The API key and keystore are git-ignored by design. Never commit them.

## Domain rules

- Average-cost basis: `avgCost = Σ(buy amount) / Σ(buy qty)` over the lifetime of a bucket
  (buys only). Realized P/L uses the same lifetime average — a documented v1 simplification
- Gold/silver per-gram prices come verbatim from goldapi.io (`price_gram_24k/22k/18k`);
  karats are never rescaled in code
- Quantities: grams (gold/silver), carats (diamond). All money in INR
- A sell can never exceed the quantity held in its bucket

## Disclaimer

Personal project for personal record-keeping. Not financial advice; price data accuracy
depends on the upstream API.

## License

[MIT](LICENSE)
