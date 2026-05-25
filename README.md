# Jemon

> Smart video search engine. Upload videos, search for moments in natural language, jump straight to the timestamp on your phone.

Jemon is an open-source pipeline for semantic moment retrieval over a personal video library. Drop in a model, point a mobile client at the API, and ask things like *"the dog catching a ball"* or *"two people shaking hands"*. The backend runs on CPU out of the box — no GPU, no Cloudflare account, no Modal subscription required.

```
┌──────────────────┐      multipart upload      ┌──────────────────┐
│ Android (Kotlin) │ ──────────────────────────▶│  FastAPI + CLIP  │
│ Compose + Media3 │ ◀────── search hits ───────│  + ChromaDB      │
└──────────────────┘   stream + seek by ms      └──────────────────┘
```

## Where V-JEPA fits

The original brief called for Meta V-JEPA, but V-JEPA is visual-only — there's no text encoder, so "dog catching a ball" has no native landing place in V-JEPA's embedding space. The pragmatic answer here is a **hybrid**: CLIP handles the text→video first pass, V-JEPA reranks the candidate set by visual cohesion.

- **Default (CLIP only).** `JEMON_EMBEDDER_BACKEND=clip` runs OpenAI CLIP (ViT-B/32) for both indexing and queries. Fastest, smallest, no V-JEPA download.
- **Hybrid (CLIP + V-JEPA rerank).** `JEMON_RERANK_BACKEND=vjepa` co-indexes V-JEPA vectors per segment, overfetches `K * rerank_overfetch` CLIP hits per query, then re-orders them by V-JEPA cohesion — segments inside a tight V-JEPA cluster get promoted, lone CLIP outliers get demoted. See `jemon/reranker.py` for the algorithm.

V-JEPA on its own (no text encoder, no rerank) would only support "find clips visually similar to this clip" — see [docs/architecture.md](docs/architecture.md) for that path plus SigLIP / InternVideo2 / LanguageBind drop-ins.

## Quick start

### Run the backend (no model download)

```bash
cd backend
python3 -m venv .venv
source .venv/bin/activate
pip install --upgrade pip setuptools
pip install -e ".[dev]"
JEMON_EMBEDDER_BACKEND=fake python -m uvicorn jemon.main:app --reload
```

Open http://localhost:8000/docs for the live API. The `fake` embedder is deterministic, CPU-cheap, and exists for development and CI. Search results won't be semantically meaningful — but every other part of the pipeline (upload, segmentation, storage, ranking, streaming) works exactly as it will with a real model.

### Run with real CLIP

```bash
cd backend
python3 -m venv .venv && source .venv/bin/activate
pip install --upgrade pip setuptools
pip install -e ".[clip]"
JEMON_EMBEDDER_BACKEND=clip python -m uvicorn jemon.main:app --reload
```

First run downloads ~600 MB. After that it's local.

### Run with CLIP + V-JEPA rerank (hybrid)

```bash
cd backend
python3 -m venv .venv && source .venv/bin/activate
pip install --upgrade pip setuptools
pip install -e ".[hybrid]"
JEMON_EMBEDDER_BACKEND=clip \
JEMON_RERANK_BACKEND=vjepa \
python -m uvicorn jemon.main:app --reload
```

First run downloads CLIP (~600 MB) **and** V-JEPA 2 ViT-L (~1.5 GB). Indexing time roughly **3–6× slower** than CLIP-only on CPU, because every segment is embedded twice and V-JEPA is much heavier. A GPU is strongly recommended for this mode.

Tunables (all `JEMON_*` env vars): `RERANK_OVERFETCH` (default 5 — how many `top_k * N` candidates CLIP returns before rerank), `RERANK_ALPHA` (default 0.5 — blend between CLIP score and V-JEPA cohesion, both min-max normalised within the query), `VJEPA_MODEL_NAME` (default `facebook/vjepa2-vitl-fpc16-256`), `RERANK_FRAMES_PER_SEGMENT` (default 16, matches the fpc16 model).

### Docker

```bash
docker compose up --build
```

Hits http://localhost:8000. Data persists in the `jemon_data` volume.

### Tests

```bash
./scripts/test.sh                  # 80 tests, ~15 s
./scripts/test.sh --run-slow       # adds the CLIP smoke test (downloads model)
```

### Android client

Open `android/` in Android Studio (Giraffe or later). Set the server URL in the in-app **Settings** screen — `http://10.0.2.2:8000` reaches your host machine from the emulator.

```bash
cd android
./gradlew testDebugUnitTest        # JVM unit tests
./gradlew assembleDebug            # build an APK
```

#### Connecting the emulator to a backend running in WSL 2

The Android emulator runs on Windows, so `10.0.2.2` points to the Windows host — not WSL. Pick one approach:

**Option A — Mirrored networking (Windows 11 + WSL 2.2+, recommended)**

Add to `C:\Users\<you>\.wslconfig`:

```ini
[wsl2]
networkingMode=mirrored
```

Then restart WSL (`wsl --shutdown`) and use `http://10.0.2.2:8000` as normal.

**Option B — Manual port proxy (Windows 10 / any WSL 2)**

1. Get your WSL IP (run in WSL):

```bash
hostname -I | awk '{print $1}'
```

2. Forward the port (run in PowerShell as Administrator, replacing `<WSL-IP>`):

```powershell
netsh interface portproxy add v4tov4 listenport=8000 listenaddress=0.0.0.0 connectport=8000 connectaddress=<WSL-IP>
netsh advfirewall firewall add rule name="WSL 8000" dir=in action=allow protocol=TCP localport=8000
```

Then use `http://10.0.2.2:8000` in the app. Re-run step 2 after each `wsl --shutdown` since the WSL IP changes.

## How it works

1. **Upload.** Mobile `POST`s a video to `/videos`. The API streams it to disk with a configurable size cap, records a row in SQLite, and enqueues an indexing job.
2. **Segment.** ffmpeg probes duration and slides a window across the video (4 s window, 2 s stride by default). Each window sends N frames into the embedder.
3. **Embed.** CLIP (or your model) turns each window into a 512-d vector. We average-pool the per-frame vectors so each segment is one searchable point.
4. **Store.** Vectors land in ChromaDB with metadata `{video_id, segment_index, start, end}`. Metadata + status live in SQLite.
5. **Search.** Text query → CLIP text encoder → cosine search → top-k hits, each pointing to a precise `(stream_url, start_ms, end_ms)`. With `JEMON_RERANK_BACKEND=vjepa`, CLIP returns `top_k * RERANK_OVERFETCH` candidates and V-JEPA cohesion-reranks them before the final top-k is returned.
6. **Play.** ExoPlayer streams `/videos/{id}/stream` with HTTP `Range`, seeks to `start_ms`, auto-pauses at `end_ms`.

## Configuration

All config is via `JEMON_*` env vars. Defaults are sane.

| Variable | Default | What it does |
|---|---|---|
| `JEMON_DATA_DIR` | `./data` | Where SQLite, uploads, thumbnails, and Chroma live. |
| `JEMON_EMBEDDER_BACKEND` | `clip` | `clip` (real) or `fake` (CI/dev). |
| `JEMON_CLIP_MODEL_NAME` | `openai/clip-vit-base-patch32` | Any HF CLIP checkpoint. |
| `JEMON_SEGMENT_SECONDS` | `4.0` | Length of each indexed window. |
| `JEMON_SEGMENT_STRIDE` | `2.0` | Stride between windows. |
| `JEMON_FRAMES_PER_SEGMENT` | `4` | Frames sampled per window. |
| `JEMON_MAX_UPLOAD_MB` | `500` | Reject larger uploads. |
| `JEMON_API_HOST` / `JEMON_API_PORT` | `0.0.0.0` / `8000` | Bind address. |
| `JEMON_RERANK_BACKEND` | `none` | `none`, `vjepa`, or `fake`. Enables hybrid rerank. |
| `JEMON_VJEPA_MODEL_NAME` | `facebook/vjepa2-vitl-fpc16-256` | HF model id for the V-JEPA reranker. |
| `JEMON_RERANK_FRAMES_PER_SEGMENT` | `16` | Frames per segment when rerank is on (V-JEPA fpc16 expects 16). |
| `JEMON_RERANK_OVERFETCH` | `5` | Pull `top_k * this` CLIP candidates before reranking. |
| `JEMON_RERANK_ALPHA` | `0.5` | Blend: `alpha * primary + (1-alpha) * cohesion`, both min-max normalised. |

## Project layout

```
jemon/
├── backend/
│   ├── jemon/         # FastAPI app + indexing pipeline
│   └── tests/         # 80 tests, ~78% coverage
├── android/           # Kotlin + Compose client
├── docs/              # Architecture notes
├── scripts/           # dev.sh, dev_clip.sh, test.sh
├── docker-compose.yml
└── .github/workflows/ # CI: backend tests + Android unit tests
```

## Roadmap

- [ ] Optional V-JEPA backend (visual similarity mode, no text search).
- [ ] Cloudflare R2 + Vectorize deployment variant.
- [ ] Multi-tenant auth (Clerk / Supabase).
- [ ] Background GPU worker via Modal.
- [ ] Push notifications when indexing finishes.
- [ ] Faceted search by date range and video metadata.

## Contributing

PRs welcome. Please run `./scripts/test.sh` and `cd android && ./gradlew testDebugUnitTest` before opening. New embedder backends should add a test that mirrors `tests/test_embedder.py::test_clip_embedder_text_and_image_share_space`, marked `@pytest.mark.slow` if it requires a model download.

## License

MIT — see [LICENSE](LICENSE).
