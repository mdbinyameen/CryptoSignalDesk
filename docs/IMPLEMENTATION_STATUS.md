# Four-hour dashboard outlook

The dashboard worker, browser summary, regression tests and README files now cover an experimental close-to-close forecast, walk-forward comparison and Long, Short or Hold views. The original rank and Android widget are unchanged.

Verified with npm test, worker build and validation, offline Pages build, browser bundle syntax check and the standalone Android SignalMath test. This repository has no Python source or pytest suite.

A public Kraken sample on 2026-12-21 at 00:58 UTC produced 128 walk-forward errors per pair and eight Hold views at 30 bp. Six pairs failed the forecast error comparison. This is a point-in-time check. It provides no independent evidence of trading profitability.

Ready for independent evaluation on longer archived market history. No execution or account integration.
