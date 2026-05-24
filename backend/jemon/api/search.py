"""Semantic search endpoint."""

from __future__ import annotations

import logging

from fastapi import APIRouter, HTTPException, Request
from sqlalchemy import select

from ..db import Video, get_sessionmaker
from ..errors import EmbedderError
from ..schemas import SearchHitOut, SearchRequest, SearchResponse
from ..services import get_context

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

    hits = ctx.vector_store.search(
        query_vec,
        top_k=req.top_k,
        video_id=req.video_id,
    )

    # Map video_ids → thumbnail_path so the response includes thumbnails without
    # an N+1 round trip on the client.
    video_ids = {h.video_id for h in hits}
    thumbs: dict[str, bool] = {}
    if video_ids:
        sm = get_sessionmaker()
        async with sm() as session:
            result = await session.execute(
                select(Video.id, Video.thumbnail_path).where(Video.id.in_(video_ids))
            )
            for vid, thumb in result.all():
                thumbs[vid] = bool(thumb)

    base = str(request.base_url).rstrip("/")
    out_hits = [
        SearchHitOut(
            video_id=h.video_id,
            segment_index=h.segment_index,
            start=h.start,
            end=h.end,
            score=h.score,
            thumbnail_url=f"{base}/videos/{h.video_id}/thumbnail" if thumbs.get(h.video_id) else None,
            stream_url=f"{base}/videos/{h.video_id}/stream",
        )
        for h in hits
    ]
    return SearchResponse(query=req.query, hits=out_hits)
