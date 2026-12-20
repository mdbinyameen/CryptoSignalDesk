#!/usr/bin/env bash
set -euo pipefail

project_root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
dist_root="$project_root/dist"

rm -rf "$dist_root"
mkdir -p "$dist_root/server" "$dist_root/.openai"
cp "$project_root/worker/index.js" "$dist_root/server/index.js"
hosting="$project_root/.openai/hosting.json"
if [[ ! -f "$hosting" ]]; then hosting="$project_root/.openai/hosting.example.json"; fi
if [[ -f "$hosting" ]]; then
  cp "$hosting" "$dist_root/.openai/hosting.json"
else
  echo "No hosting manifest; building portable worker only (not deployable)." >&2
fi

echo "Built $dist_root"
