# Crypto Signal Desk for Android

Personal Android 8.0+ app widget, not a Google Play release. Open the companion app and tap “Add to home screen,” or add “Crypto Signal Desk” from your launcher's Widgets list. Use the gear to pick one of eight spot USD pairs and a 15-minute, 1-hour, 4-hour or daily timeframe. Tap the chart or ticker to open the existing private web dashboard. Android controls periodic refresh and the circular button refreshes on demand.

The widget reads Kraken public OHLC over HTTPS. It stores the last successful public response and your widget settings only on the device. It has no credentials, analytics, trades, ads, X feed or push alerts. The only Android permission is INTERNET. A chart match uses the fixed starter rules (20-bar breakout, EMA 20/50, volume ≥1.5× the 20-bar average, simple RSI), not custom web settings. The current price uses the unclosed bar; setup status and mini candles use closed bars only.

Build: JRE 17+, Eclipse ECJ 3.40, Android SDK platform 35 and build tools 35.0.0, OpenSSL and zip. See build.sh and its variables. A personal signing key lives in .signing by default; do not share it or add it to this archive. Build outputs and cache are not source.

References:
- https://developer.android.com/develop/ui/views/appwidgets
- https://docs.kraken.com/api-reference/market-data/get-ohlc-data
