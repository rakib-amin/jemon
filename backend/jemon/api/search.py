"""Semantic search endpoints.

Two query modes:
  * `POST /search`          — text query, primary retrieval (+ optional rerank).
  * `POST /search/by-clip`  — query is an existing video clip; runs CLIP and
                              V-JEPA independently and returns both top-K
                              lists so the caller can compare them.

Plus `POST /search/judgement` for the comparison workflow: the client tells
us which side it preferred and we append a row to `data/judgements.jsonl`
for offline analysis.
"""

from __future__ import annotations

import json
import logging
from datetime import datetime, timezone
from pathlib import Path

import anyio
from fastapi import APIRouter, HTTPException, Request
from sqlalchemy import select

from ..db import Video, get_sessionmaker
from ..embedder import Embedder
from ..errors import EmbedderError, SegmentationError
from ..schemas import (
    JudgementRequest,
    JudgementResponse,
    SearchByClipRequest,
    SearchByClipResponse,
    SearchHitOut,
    SearchRequest,
    SearchResponse,
)
from ..segmenter import extract_frames, probe
from ..services import get_context
from ..vectors import SearchHit, VectorStore

router = APIRouter(prefix="/search", tags=["search"])
log = logging.getLogger(__name__)


@router.post("", response_model=SearchResponse)
async def search(req: SearchRequest, request: Request) -> SearchResponse:
    ctx = get_context()
    try:
        query_vec = ctx.embedder.embed_text(req.query)
    except EmbedderError as exc:
        log.error("embedder failed on query %r: %s", req.query, exc)
        raise HTTPException(
            status_code=503,
            detail=f"Embedder unavailable: {exc}",
        ) from exc

    fetch_k = req.top_k
    if ctx.reranker is not None:
        fetch_k = req.top_k * ctx.settings.rerank_overfetch

    hits = ctx.vector_store.search(
        query_vec,
        top_k=fetch_k,
        video_id=req.video_id,
    )

    if ctx.reranker is not None and len(hits) > 1:
        hits = ctx.reranker.rerank(
            hits,
            top_k=req.top_k,
            alpha=ctx.settings.rerank_alpha,
        )
    else:
        hits = hits[: req.top_k]

    out_hits = await _build_hit_outs(hits, request)
    return SearchResponse(query=req.query, hits=out_hits)


@router.post("/by-clip", response_model=SearchByClipResponse)
async def search_by_clip(req: SearchByClipRequest, request: Request) -> SearchByClipResponse:
    """Run CLIP and V-JEPA on the same clip and return both top-K lists.

    The two lists are computed independently so the caller can score them
    side by side. Self-matches (segments from the same video that overlap
    the query) are filtered from each list.
    """
    ctx = get_context()
    if req.end <= req.start:
        raise HTTPException(status_code=422, detail="end must be > start")

    # Look up the video file on disk.
    sm = get_sessionmaker()
    async with sm() as session:
        video = await session.get(Video, req.video_id)
    if video is None:
        raise HTTPException(status_code=404, detail=f"video {req.video_id} not found")

    video_path = Path(video.storage_path)
    if not video_path.exists():
        raise HTTPException(status_code=410, detail="video file is gone from disk")

    # Extract enough frames to satisfy whichever encoder needs more.
    # CLIP is fine with as few as 4; V-JEPA fpc16 expects 16.
    n_frames = max(
        ctx.settings.frames_per_segment,
        ctx.settings.rerank_frames_per_segment if ctx.rerank_embedder is not None else 0,
        4,
    )

    # Clamp the requested window to the actual video duration so ffmpeg
    # doesn't trip on a too-long range.
    info = await anyio.to_thread.run_sync(probe, video_path)
    clamped_end = min(req.end, info.duration)
    if clamped_end <= req.start:
        raise HTTPException(
            status_code=422,
            detail=f"requested window [{req.start}, {req.end}] is outside video duration {info.duration}",
        )

    try:
        frames = await anyio.to_thread.run_sync(
            extract_frames, video_path, req.start, clamped_end, n_frames,
        )
    except SegmentationError as exc:
        raise HTTPException(status_code=500, detail=f"frame extraction failed: {exc}") from exc

    primary_hits = _run_one_side(
        embedder=ctx.embedder,
        store=ctx.vector_store,
        frames=frames,
        top_k=req.top_k,
        exclude_video_id=req.video_id,
        exclude_start=req.start,
        exclude_end=clamped_end,
    )

    rerank_hits: list[SearchHit] = []
    vjepa_available = ctx.rerank_embedder is not None and ctx.rerank_vector_store is not None
    if vjepa_available:
        assert ctx.rerank_embedder is not None and ctx.rerank_vector_store is not None
        rerank_hits = _run_one_side(
            embedder=ctx.rerank_embedder,
            store=ctx.rerank_vector_store,
            frames=frames,
            top_k=req.top_k,
            exclude_video_id=req.video_id,
            exclude_start=req.start,
            exclude_end=clamped_end,
        )

    clip_out = await _build_hit_outs(primary_hits, request)
    vjepa_out = await _build_hit_outs(rerank_hits, request)

    return SearchByClipResponse(
        query_video_id=req.video_id,
        query_start=req.start,
        query_end=clamped_end,
        clip_hits=clip_out,
        vjepa_hits=vjepa_out,
        vjepa_available=vjepa_available,
    )


@router.post("/judgement", response_model=JudgementResponse)
async def record_judgement(req: JudgementRequest) -> JudgementResponse:
    """Append a comparison verdict to data/judgements.jsonl.

    No DB schema needed — a JSONL log is easier to grep/awk for analysis and
    survives schema churn without migrations.
    """
    ctx = get_context()
    log_path = ctx.settings.data_dir / "judgements.jsonl"

    row = {
        "ts": datetime.now(timezone.utc).isoformat(),
        "query_video_id": req.query_video_id,
        "query_start": req.query_start,
        "query_end": req.query_end,
        "winner": req.winner,
        "shown_clip_hits": req.shown_clip_hits,
        "shown_vjepa_hits": req.shown_vjepa_hits,
        "note": req.note,
        "embedder_backend": ctx.settings.embedder_backend,
        "rerank_backend": ctx.settings.rerank_backend,
    }

    def _append() -> int:
        log_path.parent.mkdir(parents=True, exist_ok=True)
        with log_path.open("a", encoding="utf-8") as f:
            f.write(json.dumps(row, ensure_ascii=False) + "\n")
        # cheap line count for the response — used as a small "x judgements
        # recorded so far" hint in the UI.
        with log_path.open("r", encoding="utf-8") as f:
            return sum(1 for _ in f)

    count = await anyio.to_thread.run_sync(_append)
    return JudgementResponse(recorded=True, judgement_count=count)


# ── helpers ───────────────────────────────────────────────────────────────

def _run_one_side(
    *,
    embedder: Embedder,
    store: VectorStore,
    frames: list,
    top_k: int,
    exclude_video_id: str,
    exclude_start: float,
    exclude_end: float,
) -> list[SearchHit]:
    """Embed the query frames and return top hits, filtering self-matches."""
    try:
        query_vec = embedder.embed_frames(frames)
    except EmbedderError as exc:
        log.warning("by-clip: embedder failed: %s", exc)
        return []

    # Overfetch a bit so filtering doesn't leave us short.
    raw = store.search(query_vec, top_k=top_k + 5)
    out: list[SearchHit] = []
    for h in raw:
        if h.video_id == exclude_video_id and _overlaps(h.start, h.end, exclude_start, exclude_end):
            continue
        out.append(h)
        if len(out) >= top_k:
            break
    return out


def _overlaps(a_start: float, a_end: float, b_start: float, b_end: float) -> bool:
    return a_start < b_end and b_start < a_end


async def _build_hit_outs(hits: list[SearchHit], request: Request) -> list[SearchHitOut]:
    """Resolve titles + thumbnail flags for a hit list in one DB round-trip."""
    video_ids = {h.video_id for h in hits}
    meta: dict[str, tuple[str, bool]] = {}
    if video_ids:
        sm = get_sessionmaker()
        async with sm() as session:
            result = await session.execute(
                select(Video.id, Video.filename, Video.thumbnail_path).where(Video.id.in_(video_ids))
            )
            for vid, filename, thumb in result.all():
                meta[vid] = (filename, bool(thumb))

    base = str(request.base_url).rstrip("/")
    return [
        SearchHitOut(
            video_id=h.video_id,
            video_title=meta.get(h.video_id, ("(unknown)", False))[0],
            segment_index=h.segment_index,
            start=h.start,
            end=h.end,
            score=h.score,
            thumbnail_url=f"{base}/videos/{h.video_id}/thumbnail"
                if meta.get(h.video_id, ("", False))[1] else None,
            stream_url=f"{base}/videos/{h.video_id}/stream",
        )
        for h in hits
    ]
