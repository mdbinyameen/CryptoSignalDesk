# Quant Signal Desk

A private, research-only crypto dashboard and a native Android research app with a home-screen widget. Neither product connects to an exchange account or places orders.

| Directory | What it contains |
| --- | --- |
| [dashboard](dashboard/) | The Worker web app: chart indicators, four-chart comparison, quantitative rankings and historical tests |
| [android](android/) | Android app and widget source, research engine, tests and APK build scripts |

## Dashboard

Requires Node.js 24+ and Bash. No package installation is required.

    cd dashboard
    node verify.mjs
    npm run build
    npm run validate
    npm run dev

The preview defaults to port 5173. Configure a hosting project separately; a hosting manifest is intentionally omitted from this repository. Optional X and model tokens belong in your host's secret store, not in Git. The ranking, market feeds and standard indicators do not require credentials.

## Android

See [build instructions](android/README.md). The app uses public Kraken market data and opens the existing private dashboard in the browser. To point a fork at another dashboard, change `Market.DASHBOARD` before rebuilding. Signing keys and APK outputs are not committed.

## Scope

The model scores a research watchlist, not a probability of profit. The historical replay tests a starter rule and is not independently validated. Review methodology and limitations in the dashboard before interpreting rankings. Private host settings, signing material, installed SDKs, cached market data and generated output are intentionally omitted.
