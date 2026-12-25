#!/usr/bin/env bash
# Run the plain-Java tests. Needs only a JDK.
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -encoding UTF-8 -d "$out" src/app/signals/cryptodesk/{SignalMath,PaperForecast,Research,Technical}.java test/{SignalMathTest,PaperForecastTest,ResearchTest}.java
for name in SignalMathTest PaperForecastTest ResearchTest; do java -cp "$out" "app.signals.cryptodesk.$name"; done
