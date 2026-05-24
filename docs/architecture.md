# Jemon architecture

## Goals

- **Works without failure.** The control plane (upload, queue, search, stream)
  is rock solid. Model-side problems are isolated so a flaky embedder or a
  corrupt frame degrades one segment, not the whole system.
- **Open source friendly.** Defaults run on CPU with no model downloads. The
  whole suite ships green out of the box.
- **Mobile-first client.** Android (Kotlin + Compose + Media3). The API is
  designed for HTTP range streaming and `seekTo(start_ms)` playback.

## Components

```
┌──────────────────────┐      multipart upload       ┌──────────────────────┐
│ Android client       │ ─────────────────────────▶ │ FastAPI HTTP API     │
│ (Kotlin + Compose)   │ ◀───────────────────────── │  · /videos           │
│ Retrofit + ExoPlayer │       JSON / video bytes    │  · /jobs/{id}        │
└──────────────────────┘                             │  · /search           │
                                                     │  · /videos/{}/stream │
                                                     │  · /videos/{}/thumbnail
                                                     └──────────┬───────────┘
                                                                │
                                ┌───────────────────────────────┼─────────────────┐
                                │                               │                 │
                          ┌─────▼─────┐                  ┌──────▼────────┐ ┌──────▼─────┐
                          │ SQLite    │                  │ Local files   │ │ ChromaDB   │
                          │ metadata  │                  │ uploads/      │ │ vectors    │
                          │ + jobs    │                  │ thumbnails/   │ │ HNSW       │
                          └───────────┘                  └───────────────┘ └────────────┘
                                                                ▲
                                                                │
                                                        ┌───────┴────────┐
                                                        │ asyncio worker │
                                                        │ (in-process)   │
                                                        │ ffmpeg → CLIP  │
                                                        └────────────────┘
```

## Embedding model

V-JEPA can't power text-to-video search alone: it has no text encoder, so
"dog catching a ball" has no vector to compare against video embeddings.
The default embedder is **CLIP** (HuggingFace `openai/clip-vit-base-patch32`),
which encodes text and video frames into a shared 512-d space.

Frame strategy: each video is cut into overlapping windows (default 4 s
window, 2 s stride). For each window we sample N frames (default 4),
embed each with CLIP's vision tower, and average-pool to a single
window-level vector. That vector is upserted into Chroma with metadata
`{video_id, segment_index, start, end}`.

The `Embedder` ABC lives in `backend/jemon/embedder.py`. To plug in a
different backend (SigLIP, InternVideo2, LanguageBind, V-JEPA), implement
the two methods and update `build_embedder`.

### Adding V-JEPA later

V-JEPA produces visual-only embeddings. To make it useful for *text* search,
you need to either:
1. Learn a small linear projection from a frozen text encoder (e.g.
   sentence-transformers) into the V-JEPA visual space. Train on captioned
   video data (Kinetics, HowTo100M).
2. Or restrict V-JEPA to *visual similarity* search: user uploads a clip
   that contains the moment they want, the API returns visually similar
   moments in the library.

The codebase supports option 2 today by passing a query video through
`Embedder.embed_frames` and reusing the existing search path.

## Vector storage

ChromaDB persistent client with `hnsw:space=cosine`. One collection
(`moments`) for all videos; filtering by `video_id` is metadata-only and
cheap. Counts are returned via `/health` for sanity checks in CI.

## Worker

We use an in-process `asyncio.Queue` worker drained by a single task.
Pipeline runs are CPU-bound, so the synchronous `index_video` call happens
in `asyncio.to_thread`. The worker:

- Marks the row `PROCESSING` before starting and `READY` / `FAILED` after.
- Catches `SegmentationError` and `EmbedderError` separately so failures
  carry actionable messages.
- **Survives crashes.** A bare-except wraps the per-job body so one bad
  upload can't kill indexing for the queue.
- Per-segment embedder failures are non-fatal: the rest of the video still
  indexes.

For horizontal scaling, swap this for Redis + RQ or Celery. The DB and
Chroma layers are unchanged.

## Streaming

Both `/videos/{id}/stream` and `/videos/{id}/thumbnail` are served by
FastAPI. The stream endpoint implements HTTP `Range` so ExoPlayer can
seek to a moment without downloading the whole file. We don't transcode
on the fly — the file uploaded is the file served.

## Deployment options

### Self-hosted (v1, default)
`docker compose up`. One container, one SQLite file, one ChromaDB
directory, one volume. Good for a single open-source user running it on
a VPS or laptop.

### Cloudflare-fronted (future)
Put a Cloudflare Worker in front for auth, presigned R2 uploads, and
edge search. The Worker forwards search queries to a small Modal job that
returns hits. R2 stores videos and thumbnails; Vectorize replaces Chroma.
See the README's *Deployment* section for the migration steps.

### GPU worker (future)
Switch `JEMON_EMBEDDER_BACKEND=clip` or a video-language model on a Modal
or RunPod GPU box. The API container stays small and stateless.

## Why not...

- **Streamlit?** Fine for a quick demo but doesn't fit a mobile client.
- **PyAV instead of subprocess ffmpeg?** PyAV is faster but adds a hard
  build dep on libav. A subprocess to `ffmpeg` is portable across all
  Linux distros and macOS, and isolates decoder bugs from the API process.
- **Postgres?** Overkill for v1. SQLite handles thousands of videos
  comfortably and zero ops. The schema is portable when you outgrow it.
- **Per-frame storage?** We average over N frames per window because
  segment-level vectors are what the search actually needs. Per-frame
  vectors are 10–50× more storage for marginal recall improvement.

## Test strategy

- **Unit tests** for `storage`, `segmenter`, `embedder` (fake backend),
  `vectors`, `pipeline`.
- **API integration tests** drive the FastAPI app via `httpx.ASGITransport`,
  upload a real (ffmpeg-generated) video, wait for the worker to drain,
  then assert search returns it.
- **Worker tests** verify happy-path indexing, corrupt-video handling,
  and that an unknown id doesn't kill the worker.
- **CLIP smoke test** is gated behind `--run-slow` so CI doesn't download
  the model.
- **Android unit tests** cover the Retrofit client (via MockWebServer),
  job-status parsing, and time formatting.

Coverage is around 78% on the Python side; the gap is mostly the
`ClipEmbedder.embed_*` paths that need the model.
