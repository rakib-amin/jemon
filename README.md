# Jemon

> Smart video search engine. Upload videos, search for moments in natural language, jump straight to the timestamp on your phone.

Jemon is an open-source pipeline for semantic moment retrieval over a personal video library. Drop in a model, point a mobile client at the API, and ask things like *"the dog catching a ball"* or *"two people shaking hands"*. The backend runs on CPU out of the box — no GPU, no Cloudflare account, no Modal subscription required.

```
┌──────────────────┐      multipart upload      ┌──────────────────┐
│ Android (Kotlin) │ ──────────────────────────▶│  FastAPI + CLIP  │
│ Compose + Media3 │ ◀────── search hits ───────│  + ChromaDB      │
└──────────────────┘   stream + seek by ms      └──────────────────┘
```

## Why CLIP, not V-JEPA?

The original brief called for V-JEPA, but V-JEPA has no text encoder — there's no shared embedding space for "dog catching a ball" to land in. The default embedder is **OpenAI CLIP (ViT-B/32)**, which encodes text and images into the same 512-d space and runs comfortably on a laptop CPU. The `Embedder` interface is small (`embed_text`, `embed_frames`); see [docs/architecture.md](docs/architecture.md) for swapping in SigLIP, InternVideo2, LanguageBind, or a custom V-JEPA + text-adapter setup.

## Quick start

### Run the backend (no model download)

```bash
cd backend
pip install -e ".[dev]"
JEMON_EMBEDDER_BACKEND=fake python -m uvicorn jemon.main:app --reload
```

Open http://localhost:8000/docs for the live API. The `fake` embedder is deterministic, CPU-cheap, and exists for development and CI. Search results won't be semantically meaningful — but every other part of the pipeline (upload, segmentation, storage, ranking, streaming) works exactly as it will with a real model.

### Run with real CLIP

```bash
cd backend
pip install -e ".[clip]"
JEMON_EMBEDDER_BACKEND=clip python -m uvicorn jemon.main:app --reload
```

First run downloads ~600 MB. After that it's local.

### Docker

```bash
docker compose up --build
```

Hits http://localhost:8000. Data persists in the `jemon_data` volume.

### Tests

```bash
./scripts/test.sh                  # 59 tests, ~15 s
./scripts/test.sh --run-slow       # adds the CLIP smoke test (downloads model)
```

### Android client

Open `android/` in Android Studio (Giraffe or later). Set the server URL in the in-app **Settings** screen — `http://10.0.2.2:8000` reaches your host machine from the emulator.

```bash
cd android
./gradlew testDebugUnitTest        # JVM unit tests
./gradlew assembleDebug            # build an APK
```

## How it works

1. **Upload.** Mobile `POST`s a video to `/videos`. The API streams it to disk with a configurable size cap, records a row in SQLite, and enqueues an indexing job.
2. **Segment.** ffmpeg probes duration and slides a window across the video (4 s window, 2 s stride by default). Each window sends N frames into the embedder.
3. **Embed.** CLIP (or your model) turns each window into a 512-d vector. We average-pool the per-frame vectors so each segment is one searchable point.
4. **Store.** Vectors land in ChromaDB with metadata `{video_id, segment_index, start, end}`. Metadata + status live in SQLite.
5. **Search.** Text query → CLIP text encoder → cosine search → top-k hits, each pointing to a precise `(stream_url, start_ms, end_ms)`.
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

## Project layout

```
jemon/
├── backend/
│   ├── jemon/         # FastAPI app + indexing pipeline
│   └── tests/         # 59 tests, ~78% coverage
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
