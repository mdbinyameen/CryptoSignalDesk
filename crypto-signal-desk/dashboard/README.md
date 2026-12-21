# Quant Signal Desk — quantitative research dashboard

A read-only spot-USD research terminal for eight Kraken pairs. It does not connect to exchange accounts, execute orders, estimate a probability of profit, or manage a real portfolio.

## Reproduce the checks

Requires Node.js 24+ and Bash; no package installation.

```sh
npm test
npm run build
npm run validate
npm run dev
```

Preview defaults to port 5173. Tests are deterministic synthetic market fixtures and mocked upstream responses, not evidence of investment performance.

The build creates `dist/server/index.js` with an ESM `default.fetch` export. If a real hosting manifest is supplied at `.openai/hosting.json` (or an example exists at `.openai/hosting.example.json`), it is copied into the artifact. Otherwise the build and local validation are portable; deployment is **not** validated. Run `npm run validate:hosting` before deployment to require a manifest. Do not commit a private project ID or secrets.

Optional host secrets: `X_BEARER_TOKEN` and `OPENAI_API_KEY`. Both can incur costs. Only enable these endpoints in an authenticated, rate-limited private deployment. Same-origin checks are not user authentication. News headlines and X counts are separate context and do not contribute to the model. All ranking and risk analytics work without model credentials.

## Browser edition on GitHub Pages

[Open the public browser dashboard](https://mdbinyameen.github.io/QuantSignalDesk/). GitHub Actions publishes the static version on changes to the dashboard and refreshes the public market-data snapshots twice per hour (scheduled runs can be delayed). The browser first requests public Kraken market data, otherwise it reads the last deployed snapshot. The original observation timestamp and closed-candle freshness checks remain enforced; a fallback snapshot may not qualify for a current score or signal. Private AI and X endpoints are disabled. Headline context is collected during the scheduled build and stays separate from the score.

Build the browser edition locally with `node scripts/build-pages.mjs --offline` to create `dist/pages` without fetching market data, or omit `--offline` to include current public snapshots. Serve the directory through HTTP rather than opening the file directly. The offline build contains no invented market data.

## Four-hour directional outlook

The [multi-year study](../../docs/BACKTEST.md) reports out-of-sample forecast error and simulated long and short trades by cost assumption.

The live action stays at Hold because the holdout failed the zero-return benchmark and the after-cost test. The expandable rows still show experimental signals for research. Select a coin for its reason and expand its ranked row for the evidence. The horizon starts at the last completed hourly close, so some of the four hours may already have elapsed. The target is the percentage change between closes before costs. It does not use the displayed live price as an entry.

- Work backwards from the latest completed hour in four-hour blocks. Group each outcome by whether the preceding four-hour return was positive or nonpositive. Blend the matching mean and fraction of positive outcomes with their pooled equivalents using 20 pooled observations as prior weight. P10 and P90 are raw matching sample percentiles. They carry no coverage guarantee.
- Start [walk-forward evaluation](https://otexts.com/fpp3/tscv.html) after 50 outcomes. Predict each subsequent block before adding it. Compare root mean squared error in percentage points against the expanding historical mean. Require 30 evaluated blocks and 20 current matches. The test measures gross return error only. It does not validate the probability, the decision filters or trading profit.
- Long requires positive expected return and at least 55% estimated chance of a rise. Short requires negative expected return and at most 45% chance of a rise. Both require strictly lower error than the baseline and an absolute expected move greater than the round-trip cost scenario (default 30 bp).
- The close, EMA20 and EMA50 must be ordered in the indicated direction on both 1H and 4H. BTC must be above its 4H EMA50 for Long or at/below for Short. Require a valid score, turnover of at least $1m, spread within both 30 bp and the cost scenario, and hourly ATR of 0.1–3.5%. The separate breakout screen can disagree.
- Otherwise Hold means abstain from new positions. The dashboard has no knowledge of existing holdings. Short is a bearish research label only. Borrow availability, funding, margin and liquidation are unmodeled. All thresholds are experimental. Less than a month of hourly history cannot establish durable predictive skill.

## Model and evidence

- **Data admission:** strict positive-price OHLC, nonnegative volume, finite values, ordered and contiguous UTC bar opens. Kraken's final bar is display-only. A current signal must use the most recently completed candle; a missing candle, duplicate timestamp or malformed series fails closed. An asset can be unavailable rather than showing a fabricated value.
- **Rank:** explicit 0–100 heuristic (trend 30, momentum 25, liquidity 20, risk 15, relative return 10), not fitted alpha or a calibrated probability. Requires current 1H/4H data, finite quotes, 240 complete hourly returns aligned with BTC and a defined relative return. Current review checks are separate from score and include exact freshness, liquidity/spread, ATR, trend/regime, breakout and cost-scenario consistency. A pass is a research screen, not a trade recommendation.
- **Trade replay:** fixed starter-rule replay with 159 closed bars of warm-up, signal at close, next-bar open entry, exit at the 12th holding-bar close, no overlapping positions. The user-specified round-trip cost is a multiplicative haircut to exit proceeds relative to gross return. Scheduled same-asset buys and identically timed BTC windows are comparators; paired excess is measured in percentage points. An exploratory block bootstrap (2,000 resamples, three-trade blocks, at least 12 observations) cannot establish out-of-sample evidence. Compounded return and exit-only drawdown assume sequential reinvestment and do not model intratrade equity.
- **Comparison risk:** hypothetical equal-weight, hourly-rebalanced basket of selected charts, not actual holdings. Uses 240 aligned arithmetic hourly returns, sample covariance, volatility annualized by √8,760, empirical worst-5% mean loss, peak-to-trough compounded drawdown, BTC beta, and covariance contribution to basket variance. A BTC −5% shock shows linear beta sensitivity only and excludes residual risk. No diversification benefit is inferred without the matched return sample.
- **Limitations:** the REST OHLC response contains at most 720 recent candles, so hourly history covers less than 30 days. The replay evaluates the starter signal, not the full cross-sectional rank, 4H market regime, or liquidity filters. Current spread and turnover do not represent historical execution. Fee tiers, price impact, order-book depth, latency, outages, survivor bias, multiple testing, and changing regimes are unmodeled. The cost scenario is not a fill estimate.

Do not promote this model into capital allocation without an independently held-out, multi-regime walk-forward study using archived timestamped OHLC, spreads and realistic execution assumptions. Record frozen rules, data vintages, benchmark, turnover, fee/slippage sensitivity and uncertainty before inspecting out-of-sample returns.

## Source contracts

- [Kraken spot OHLC](https://docs.kraken.com/api-reference/market-data/get-ohlc-data)
- [Kraken spot ticker](https://docs.kraken.com/api-reference/market-data/get-ticker-information)
- [Kraken downloadable historical OHLCVT](https://support.kraken.com/articles/360047124832-downloadable-historical-ohlcvt-open-high-low-close-volume-trades-data)

Edit `worker/index.js` rather than generated output. The worker embeds the browser script, so the same research functions are exercised in tests and used by the dashboard.
