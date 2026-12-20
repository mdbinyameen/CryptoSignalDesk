# Sites Worker ESM starter

Use this starter for a static microsite, click counter, or simple internal UI whose state is browser-scoped. It has no dependencies and needs no install.

Edit `worker/index.js`, then publish through the Sites hosting workflow with this starter's build and validation in `commands`.

The build copies only `worker/index.js` and `.openai/hosting.json`. Do not add standalone asset files. Embed any essential raster bytes in `worker/index.js` and serve or reference them as a data URL.

Pass these argument arrays as `commands`:

```json
[
  ["bash", "scripts/build.sh"],
  ["node", "scripts/validate-artifact.mjs"]
]
```

The deterministic build produces:

```text
dist/
├── .openai/
│   └── hosting.json
└── server/
    └── index.js
```

`dist/server/index.js` is an ES module with a default export containing `fetch(request, env, ctx)`. Edit `worker/index.js`, not the generated file under `dist/`.

# Crypto Signal Desk
Private read-only practice/research watchlist. Market data is from Kraken spot OHLC. RSS is from CoinDesk and The Block. News title matches and X counts are context, not price confirmation. No orders or exchange credentials. Rules are starter examples editable per browser.

Optional protected Site secrets: X_BEARER_TOKEN (authenticated recent counts; X can bill usage) and OPENAI_API_KEY (on-demand brief; API can bill usage). Never put either in client code. The copy prompt works without either secret. No secrets are required for market data or RSS.

The chart can display OHLC and volume, 30–240 calendar bars from the selected interval, an optional unfinished candle, EMA (20/50/200), Bollinger Bands, and prior breakout levels. The technical readout uses only completed candles: Wilder RSI/ADX/ATR, MACD, stochastic, OBV change, approximate UTC-session VWAP, support/resistance, previous-bar pivots, range retracements and descriptive candle patterns. The existing starter screener retains simple RSI and its original EMA lookback.

The portfolio screen is a fixed 1H/4H, spot-USD, research-only ruleset. See the visible Method section for scoring weights, setup gates, return sampling, fees, and the historical test. The comparison view supports up to four user-selected candlestick charts and a BTC or pairwise correlation readout. The separate editable starter screener and Android snapshot are unchanged.
