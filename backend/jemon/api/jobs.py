"""Job status endpoint. Used by the mobile client to poll while indexing."""

from __future__ import annotations

from fastapi import APIRouter, HTTPException

from ..db import Video, get_sessionmaker
from ..schemas import JobStatusOut

router = APIRouter(prefix="/jobs", tags=["jobs"])


@router.get("/{video_id}", response_model=JobStatusOut)
async def get_job(video_id: str) -> JobStatusOut:
    sm = get_sessionmaker()
    async with sm() as session:
        video = await session.get(Video, video_id)
    if video is None:
        raise HTTPException(status_code=404, detail="Job not found")
    return JobStatusOut(
        video_id=video.id,
        status=video.status,
        error_message=video.error_message,
        segment_count=video.segment_count,
        duration_seconds=video.duration_seconds,
    )
