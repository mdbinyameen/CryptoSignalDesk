# Multi-year backtest and Quant Signal Desk rebrand

The dashboard now publishes a historical evidence gate and links to the long and short replay. The research directory contains the repeatable Coinbase downloader and walk-forward replay. The dashboard, Android display name and icon, APK artifact, READMEs and GitHub project use the Quant Signal Desk brand. The Android package ID stays compatible with existing installs signed by the same key.

The 4.75-year dataset yielded 24,192 matched held-out forecasts. The zero-return benchmark beat both fitted models in RMSE. Both modeled sides had negative mean returns at 30 bp, so the dashboard stays at Hold. See the [backtest](BACKTEST.md) for cost sensitivity, coverage and venue limitations.

Verified with dashboard tests, worker build and validation, offline Pages build and syntax checks, Android standalone signal tests, and a full historical replay. This repository has no Python source or pytest suite.

Ready for independent testing of a new model on a fresh holdout and venue-specific execution data.

## 24-hour and 72-hour paper release

Added a selectable Kraken fee tier and a browser paper-signal panel, shared model and fees, a repeatable replay, and the [longer holding-period study](HOLDING_PERIODS.md). Both horizons remain experimental. The October calendar was previously used for four-hour targets. Neither candidate cleared the 80 bp fee-tier gate.

Verified the replay, dashboard regression suite, Worker build and validation, offline Pages build, bundle syntax and stale/gap checks. Ready for paper testing and independent forward validation.

## Native Android market screen

The launcher and home-screen widget chart now open a native Android screen with Kraken candles, candle inspection, one-minute refresh, and both fee-adjusted paper forecasts. The wallet control hands off to Uniswap for self-custody connection and swap approval. Forecasting and charting stay in the Android app. Android forecast tests check numerical parity against the verified web model. No real swaps were submitted during testing.

## Native research app

The launcher now opens a four-tab app with market regime, coin research, portfolio risk and the existing forecasts. `ResearchTest` checks the regime port against scores produced by the original Python model, plus risk math, look-ahead and missing-data guards. None of these additions changes the Hold action or claims a trading edge.

## First Google Play build

The Uniswap handoff was removed before the first Play upload. The app has no wallet or trading feature.
