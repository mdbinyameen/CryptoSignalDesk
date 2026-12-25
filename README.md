<img src="docs/quant-signal-desk.svg" width="48" height="48" alt="Quant Signal Desk icon">

# Quant Signal Desk

A crypto market research dashboard for eight USD spot pairs, with four-hour forecasts, Long / Short / Hold research signals, transaction-cost sensitivity and portfolio risk. The native Android app adds a market regime score, a research note for each coin, portfolio risk and stress tests. It also has paper forecasts, a home-screen widget and a self-custody wallet handoff for swaps.

- [Open the dashboard](https://mdbinyameen.github.io/QuantSignalDesk/)
- [Test 24-hour and 72-hour paper signals and review the Kraken replay](docs/HOLDING_PERIODS.md)
- [View the multi-year backtest and reproduce it](docs/BACKTEST.md)
- [Build the dashboard](crypto-signal-desk/dashboard/README.md)
- [Download the Android APK from Actions](https://github.com/mdbinyameen/QuantSignalDesk/actions/workflows/verify-and-apk.yml)

Live data comes from Kraken. Historical validation uses Coinbase USD spot candles. Hold means no new position, and Short indicates a bearish view. The live action stays at Hold while the tested models lack an after-cost edge. The software has no account access or order execution.
