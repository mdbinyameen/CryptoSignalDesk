# Kraken 24-hour and 72-hour paper signals

The dashboard's paper signals use separate volatility-scaled ridge fits for 24-hour and 72-hour holding periods on the eight Kraken USD spot pairs. Choose a coin and taker fee tier to see the expected underlying move, the expected net return in either direction, paper Long/Short/Hold and simulated entry and exit times. The main dashboard action remains Hold. The Android companion links to the browser dashboard.

## Test design

Training spans January 2022 through June 2026 on Kraken's archived four-hour candles. Parameters were frozen before the longer-horizon evaluations for July–September and October 2026. The October prices use new return targets and the same calendar previously inspected for the four-hour study. Treat October as an out-of-sample comparison for the fixed fits, with no independent new calendar holdout.

The replay takes a fixed UTC grid spaced by each holding period, waits four hours after the forecast, enters at the next modeled open and exits at the 24-hour or 72-hour close. Every observation uses non-overlapping positions per asset. Matching requires a complete traded candle window and a corresponding legacy conditional-mean forecast. The dashboard updates previews as each four-hour candle closes, so it can show origins outside the replay grid.

Both models use the same $1 million trailing daily turnover threshold and require at least 15 bp of expected net return before a paper entry. The fee scenarios use 80 or 38 bp in taker fees per fill and 5 bp of adverse execution per fill. Shorts reserve 2 bp upfront plus 2 bp per four hours, totaling 14 bp for 24 hours and 38 bp for 72 hours. Actual margin pricing, eligibility, borrow availability, order-book impact and fill prices vary. P&L uses fixed initial notional per trade and excludes liquidation and portfolio sizing.

Promotion requires lower forecast RMSE than both baselines, at least 30 profitable-on-average trades on each side at the entry fee tier, and positive 95% block-bootstrap lower bounds relative to cash and the legacy strategy in both evaluated periods. Both horizons failed the gate.

- [Kraken OHLCVT archive](https://support.kraken.com/articles/360047124832-downloadable-historical-ohlcvt-open-high-low-close-volume-trades-data)
- [Kraken Pro fee schedule](https://www.kraken.com/pro/fees)
- [Kraken margin fees](https://support.kraken.com/articles/206161568-what-are-the-fees-opening-and-rollover-for-trading-using-margin-)

## Matched forecasts and October trades

| Horizon | Period | Forecasts | Ridge RMSE | Legacy RMSE | Flat RMSE |
|---|---|---:|---:|---:|---:|
| 24h | July–September | 728 | 3.534 pp | 3.635 pp | 3.541 pp |
| 24h | October | 240 | 2.464 pp | 2.595 pp | 2.450 pp |
| 72h | July–September | 197 | 5.471 pp | 6.138 pp | 5.624 pp |
| 72h | October | 75 | 3.353 pp | 3.824 pp | 3.181 pp |

| Horizon | Model | Taker per fill | Long count / mean net | Short count / mean net |
|---|---|---:|---:|---:|
| 24h | Ridge | 80 bp | 0 / — | 0 / — |
| 24h | Ridge | 38 bp | 0 / — | 0 / — |
| 24h | Legacy | 80 bp | 5 / -3.19% | 0 / — |
| 24h | Legacy | 38 bp | 12 / -1.81% | 0 / — |
| 72h | Ridge | 80 bp | 0 / — | 0 / — |
| 72h | Ridge | 38 bp | 5 / -3.70% | 2 / +0.33% |
| 72h | Legacy | 80 bp | 14 / -3.43% | 6 / +0.73% |
| 72h | Legacy | 38 bp | 23 / -2.74% | 21 / +0.40% |

The 72-hour ridge triggered two shorts at 38 bp in October. Their positive average is based on too few trades to support promotion. Neither horizon produced a candidate trade at 80 bp.

## Reproduce

Use Node 24 or newer. Place the eight Kraken 240-minute archive CSVs in a data directory as `BTC.csv`, `ETH.csv` and so on. Place the saved Kraken REST four-hour arrays in the same directory as `BTC.fresh.json` and so on, covering late August through October 31. From the dashboard directory run:

```sh
node research/holding.mjs archive 6 /path/to/data
node research/holding.mjs fresh 6 /path/to/data
node research/holding.mjs archive 18 /path/to/data
node research/holding.mjs fresh 18 /path/to/data
```

Machine-readable results and the data digests are included with the release.
