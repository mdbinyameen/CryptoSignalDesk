# Four-hour forecast and trade replay

The experiment compares the legacy conditional return mean, a fixed-penalty ridge model fit to trailing volatility-scaled 4-hour and 24-hour returns, and a zero-return forecast. The ridge model has no intercept and uses a penalty of 40 on its two standardized predictors. Prices and features are available at each forecast origin. Each forecast refits using up to 719 closed hourly candles, and the observations are sampled on non-overlapping four-hour UTC windows.

The archive spans January 2022 through September 2026. The first three years are reported as development history. January 2025 through September 2026 is reserved as the evaluation period. Windows touching missing or zero-volume hours are excluded, including hours in the trend lookback and execution window. Unmatched prediction origins are also excluded. Asset membership is the current app watchlist and introduces survivorship bias.

The candidate is eligible for live use only if holdout RMSE beats both baselines, the paired weekly bootstrap comparison with the legacy model excludes zero in its favor, Brier score is no worse, and both sides have at least 30 trades with positive mean net returns at 30 bp. The trade replay uses the existing directional gates with Coinbase OHLCV as a liquidity proxy. These conditions are screening criteria. A future venue-specific evaluation is needed before sizing live risk.

Forecast error is measured close to close. Simulated trades enter at the next bar's open and exit at the fourth holding bar's close, with no overlap per asset. Costs of 15, 30, 60 and 100 bp are subtracted from signed returns. The replay has no quotes, book depth, borrow, funding, margin or execution latency. Gross short P&L is modeled as the negative underlying return. The live dashboard uses Kraken, so Coinbase results are indicative research.

## Reproduce

From the dashboard directory with Node.js 24 or newer:

```sh
node research/fetch.mjs /path/to/candle-cache
node research/backtest.mjs /path/to/candle-cache > backtest.json
```

The [Coinbase Exchange candles API](https://docs.cdp.coinbase.com/api-reference/exchange-api/rest-api/products/get-product-candles) provides the source bars. The report includes a SHA-256 digest of the normalized data. Prices and individual trades are kept outside the repository.

## Observed results

| Period | Matched forecasts | Legacy RMSE | Ridge RMSE | Zero-return RMSE | Legacy sign accuracy | Ridge sign accuracy |
|---|---:|---:|---:|---:|---:|---:|
| 2022–2024 development | 43,241 | 1.836 | 1.846 | 1.828 | 50.08% | 49.25% |
| 2025–Sep 2026 holdout | 24,192 | 1.664 | 1.674 | 1.656 | 49.73% | 49.74% |
| 2025 | 14,304 | 1.854 | 1.863 | 1.845 | 49.52% | 49.57% |
| 2026 through September | 9,888 | 1.342 | 1.355 | 1.337 | 50.03% | 49.99% |

RMSE is in percentage points. On the holdout, the paired 95% week-bootstrap interval for ridge minus legacy MSE was [0.0118, 0.0628] squared percentage points. Brier scores for a positive return were 0.2522 for legacy and 0.2553 for ridge. Nominal P10–P90 range coverage was 79.3% and 78.9% respectively.

| Model | Round trip | Long trades | Long net mean | Long win rate | Short trades | Short net mean | Short win rate |
|---|---:|---:|---:|---:|---:|---:|---:|
| Legacy | 15 bp | 59 | -0.477% | 30.5% | 213 | -0.148% | 35.2% |
| Legacy | 30 bp | 7 | -1.085% | 28.6% | 117 | -0.634% | 30.8% |
| Legacy | 60 bp | 0 | — | — | 0 | — | — |
| Legacy | 100 bp | 0 | — | — | 0 | — | — |
| Ridge | 15 bp | 386 | -0.051% | 44.3% | 272 | +0.036% | 47.1% |
| Ridge | 30 bp | 225 | -0.169% | 42.2% | 129 | -0.248% | 41.9% |
| Ridge | 60 bp | 83 | -0.631% | 43.4% | 49 | -0.686% | 36.7% |
| Ridge | 100 bp | 18 | -1.778% | 33.3% | 15 | -1.266% | 33.3% |

| Pair | Trade-bearing hours | Matched holdout forecasts | Legacy RMSE | Ridge RMSE | Zero RMSE |
|---|---:|---:|---:|---:|---:|
| BTC | 41,603 | 3,024 | 0.931 | 0.940 | 0.926 |
| ETH | 41,603 | 3,024 | 1.437 | 1.448 | 1.431 |
| SOL | 41,601 | 3,024 | 1.621 | 1.622 | 1.616 |
| XRP | 28,196 | 3,024 | 1.652 | 1.675 | 1.643 |
| ADA | 41,601 | 3,024 | 2.026 | 2.040 | 2.015 |
| LINK | 41,601 | 3,024 | 1.784 | 1.785 | 1.776 |
| DOGE | 41,601 | 3,024 | 1.791 | 1.802 | 1.783 |
| AVAX | 41,602 | 3,024 | 1.833 | 1.846 | 1.826 |

Normalized candle digest `13638346df36aecca9bdc2a207eac50ad6b690ace7d75f6eb5b14e8997326bc6`. See the [machine-readable results](backtest-results.json) for per-pair metrics and coverage.

## Live decision

The candidate failed the promotion criteria. Both models trailed the zero-return benchmark, and both trade directions lost money on average at the 30 bp cost assumption. The legacy forecast remains visible for research, with a Hold action for every pair. The small positive ridge short average at 15 bp is sensitive to costs and excludes borrow and funding.
