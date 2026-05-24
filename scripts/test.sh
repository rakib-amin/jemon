#!/usr/bin/env bash
# Run the full test suite. Pass --run-slow to include the CLIP smoke test.
set -euo pipefail

cd "$(dirname "$0")/../backend"
exec python -m pytest tests/ -v "$@"
