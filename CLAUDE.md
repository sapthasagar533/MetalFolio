# MetalFolio — Precious Metals Portfolio Tracker

Personal Android app tracking a gold/silver/diamond portfolio: BUY/SELL transactions,
average-cost valuation against live spot prices (goldapi.io), consolidated INR value.
**Offline-first. Room is the single source of truth. No backend, no auth, no analytics.**

> Phase 0 stub — expanded as phases land. Implementation plan: approved 2026-06-05.

## Architecture (MVVM)

```
Composable screen → ViewModel (StateFlow) → PortfolioRepository → Room DAOs
                                                  └→ PriceProvider (goldapi.io)
```

- `domain/` — pure Kotlin: models + `PortfolioCalculator` (valuation engine, unit-tested; the core of the app)
- `data/db/` — Room: `transactions`, `prices`, `fetch_meta`
- `data/price/` — `PriceProvider` interface + `GoldApiPriceProvider` (swappable source)
- `ui/` — Compose + Material 3, one package per screen, manual DI via `AppContainer` on the `Application`

## Domain rules (do not break)

- 5 valuation buckets: `GOLD_K24, GOLD_K22, GOLD_K18, SILVER, DIAMOND`. Each gold purity is
  its own holding — 22K is never valued at the 24K rate.
- Average-cost basis: `avgCost = Σ(buy amount) / Σ(buy qty)` (lifetime, buys only).
  Realized P/L uses the same lifetime average — documented v1 simplification.
- Gold/silver per-gram prices come verbatim from goldapi.io (`price_gram_24k/22k/18k`);
  never rescale karats in code. Diamond is manually valued (₹/carat).
- Quantities: grams (gold/silver), carats (diamond). All money INR, lakh/crore grouping.
- API quota (free tier 100 req/month): auto-fetch only if cache >24h old (2 requests:
  XAU+XAG); manual refresh floored at 60 min. App must never block on the API.

## Build & run

```bash
./gradlew testDebugUnitTest        # JVM unit tests (valuation engine etc.)
./gradlew assembleDebug            # build APK
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

- JDK 17, Android SDK at `~/Library/Android/sdk` (see `local.properties`)
- `local.properties` also holds `GOLD_API_KEY` (goldapi.io) → `BuildConfig.GOLD_API_KEY`.
  Git-ignored; never hardcode or commit the key.
- Versions pinned in `gradle/libs.versions.toml`. AGP 9.2 with `android.builtInKotlin=false`
  (explicit KGP 2.3.x for Compose/serialization/KSP plugins — revisit before AGP 10).
- minSdk 26 / target+compile 36.

## Conventions

- Conventional Commits, no JIRA id: `feat(data): add portfolio calculator`
- Commits only at phase boundaries with explicit user approval
- Remote: `github.com/sapthasagar533/MetalFolio` (since v0.1.0); push only with user approval
- Tests: JVM-only; valuation logic must keep worked-numeric-example coverage
