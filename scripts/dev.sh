#!/usr/bin/env bash
# Launch the backend with the fake embedder for local dev (no model download).
set -euo pipefail

cd "$(dirname "$0")/.."

export JEMON_DATA_DIR="${JEMON_DATA_DIR:-./data}"
export JEMON_EMBEDDER_BACKEND="${JEMON_EMBEDDER_BACKEND:-fake}"
export JEMON_API_HOST="${JEMON_API_HOST:-0.0.0.0}"
export JEMON_API_PORT="${JEMON_API_PORT:-8000}"

cd backend
exec python -m uvicorn jemon.main:app --host "$JEMON_API_HOST" --port "$JEMON_API_PORT" --reload
