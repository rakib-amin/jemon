#!/usr/bin/env bash
# Launch the backend with the real CLIP embedder. Downloads ~600MB on first run.
set -euo pipefail

cd "$(dirname "$0")/.."

export JEMON_DATA_DIR="${JEMON_DATA_DIR:-./data}"
export JEMON_EMBEDDER_BACKEND=clip
export JEMON_CLIP_MODEL_NAME="${JEMON_CLIP_MODEL_NAME:-openai/clip-vit-base-patch32}"
export JEMON_API_HOST="${JEMON_API_HOST:-0.0.0.0}"
export JEMON_API_PORT="${JEMON_API_PORT:-8000}"

cd backend
pip install -e ".[clip]" >/dev/null
exec python -m uvicorn jemon.main:app --host "$JEMON_API_HOST" --port "$JEMON_API_PORT"
