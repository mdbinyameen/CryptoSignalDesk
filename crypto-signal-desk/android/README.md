# Quant Signal Desk for Android

The native Android 8.0+ app opens on four tabs.

- **Markets** scores the crypto regime from 0 to 100 and summarizes eight coins.
- **Research** gives each coin a stance with its supporting evidence and risks. A technical read shows weekly, daily and four-hour trend, RSI, MACD, ADX, volume and the nearest support and resistance. The tab also covers volatility, value at risk, expected shortfall, drawdown, Sharpe, beta, futures funding and a costed replay of the 200-day trend rule.
- **Portfolio** takes your coin quantities and cash, then shows risk, stress tests and each coin's share of risk. Entries stay on the device.
- **Forecasts** shows the paper forecasts described below.

The first three tabs use up to 720 closed daily Kraken candles and Kraken Futures tickers. They refresh when opened if data is over 15 minutes old. Analysis needs one gap-free year for the coin and BTC. Risk figures replay past returns, so future losses can be larger.

The regime score ports the MIT-licensed [crypto-regime-analyzer](https://github.com/tradermonty/claude-trading-skills). Kraken has no BTC dominance series, so that 15% weight is redistributed. The score covers eight fixed coins instead of the top 20, uses Kraken funding instead of Binance, and has no validated predictive power. The stance counts trend evidence and is not a forecast.

## Forecast screen

The forecast screen shows Kraken's 4H candlesticks and 24H/72H paper forecasts. The chart refreshes every minute while open. Tap a closed candle to inspect OHLC, or tap **Refresh chart** for a new quote. The latest displayed price comes from Kraken's unfinished candle, while forecasts use complete synchronized asset and BTC candles. The app displays stale prices with timestamps and suppresses forecasts if current data is missing.

Pick a Kraken taker-fee scenario to see modeled net long and short returns. The native and web forecast math use the same frozen model. Hold remains the dashboard action. The Android widget opens this native screen from its chart and opens widget settings from its gear.

**Connect wallet and swap** opens the [official Uniswap swap interface](https://app.uniswap.org/swap) through Android. Connect a self-custody wallet there and select the network, tokens and amount yourself. The wallet handles authorization. Quant Signal Desk does not collect wallet credentials, create transactions or pass Kraken forecast values to Uniswap. The Android app needs only INTERNET permission.

Build: JRE 17+, Eclipse ECJ 3.40, Android SDK platform 35 and build tools 35.0.0, OpenSSL and zip. See build.sh and its variables. A personal signing key lives in .signing by default; do not share it or add it to this archive. Build outputs and cache are not source.

References:
- https://developer.android.com/develop/ui/views/appwidgets
- https://docs.kraken.com/api-reference/market-data/get-ohlc-data

## Signal-only regression tests (no Android SDK)

With a JDK installed, from this directory:

```sh
mkdir -p build/signal-tests
javac -d build/signal-tests src/app/signals/cryptodesk/SignalMath.java test/SignalMathTest.java
java -cp build/signal-tests app.signals.cryptodesk.SignalMathTest
javac -encoding UTF-8 -d build/signal-tests src/app/signals/cryptodesk/{SignalMath,Research,Technical}.java test/ResearchTest.java
java -cp build/signal-tests app.signals.cryptodesk.ResearchTest
```

The test verifies the latest completed UTC bar, gaps, duplicates, invalid OHLC and warm-up requirements using synthetic data. It does not validate Android rendering, Kraken connectivity or APK signing. The widget's fixed starter rules remain separate from the dashboard ranking.

## Download a CI-built test APK

Open the repository's **Actions** tab, select **Verify and build Android APK**, and download the `Quant-Signal-Desk-APK` artifact from a successful run. The ZIP contains an APK and SHA-256 checksum. It is intended for personal testing on Android 8.0+ and is not a Google Play release.

The CI build signs with a newly generated test key on every run. Android will not accept it as an in-place update of a build signed with another key. To retain upgrade compatibility, use the same private signing key with a local build script; never commit or share that key. Uninstalling an earlier incompatible build removes its local widget settings and saved holdings.

With a conventional Android SDK (platform 36, build tools 35.0.0), JDK 17+, OpenSSL and zip, run `bash build-standard.sh`. Local builds create a signing key in `.signing` once and reuse it, so later builds install as updates. Back up that directory. To build against another installed platform, set `PLATFORM` to its `android.jar`.

Set `BUNDLETOOL` to the path of [bundletool](https://github.com/google/bundletool/releases) to also build the signed App Bundle that Google Play requires.
