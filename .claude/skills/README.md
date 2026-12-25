# Vendored market research skills

Unmodified copies, both under the MIT License.

| Source | Commit | Skills |
|---|---|---|
| [agiprolabs/claude-trading-skills](https://github.com/agiprolabs/claude-trading-skills) ([license](LICENSE-agiprolabs.md)) | `981e1d736cdc02bdc1c55c74ec9224e956414706` | regime-detection, volatility-modeling, risk-management, position-sizing, portfolio-analytics, correlation-analysis, walk-forward-validation |
| [tradermonty/claude-trading-skills](https://github.com/tradermonty/claude-trading-skills) ([license](LICENSE-tradermonty)) | `402a117d9c3c26eb447e8bfd0237fea3173a04f3` | crypto-regime-analyzer, backtest-expert |

These skills help Claude Code work on this repository. The Android app does not run them. It ports the regime scoring from `crypto-regime-analyzer` into `Research.java`.

Crypto trades every day. Use 365 periods when annualizing daily returns, including where `portfolio-analytics` uses 252. Commands in the tradermonty skills start with `skills/`; run them from this repository as `.claude/skills/`.
