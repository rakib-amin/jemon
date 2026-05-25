"""Pydantic request/response schemas for the API."""

from __future__ import annotations

from datetime import datetime

from pydantic import BaseModel, Field

from .db import JobStatus


class VideoOut(BaseModel):
    id: str
    filename: str
    content_type: str
    size_bytes: int
    duration_seconds: float | None
    status: JobStatus
    error_message: str | None
    segment_count: int
    thumbnail_url: str | None
    stream_url: str
    created_at: datetime
    updated_at: datetime


class UploadResponse(BaseModel):
    video_id: str
    status: JobStatus
    status_url: str


class JobStatusOut(BaseModel):
    video_id: str
    status: JobStatus
    error_message: str | None
    segment_count: int
    duration_seconds: float | None


class SearchRequest(BaseModel):
    query: str = Field(min_length=1, max_length=512)
    top_k: int = Field(default=10, ge=1, le=100)
    video_id: str | None = None


class SearchHitOut(BaseModel):
    video_id: str
    video_title: str
    segment_index: int
    start: float
    end: float
    score: float
    thumbnail_url: str | None
    stream_url: str


class SearchResponse(BaseModel):
    query: str
    hits: list[SearchHitOut]


class SegmentOut(BaseModel):
    video_id: str
    segment_index: int
    start: float
    end: float
    thumbnail_url: str | None


class SegmentListOut(BaseModel):
    video_id: str
    segments: list[SegmentOut]


class ErrorOut(BaseModel):
    error: str
    detail: str | None = None


class HealthOut(BaseModel):
    status: str
    embedder: str
    vector_count: int


# ── Query-by-clip / side-by-side comparison ───────────────────────────────
#
# These power the "is V-JEPA better than CLIP" research workflow. Same video
# clip goes through both encoders, both produce their own top-K. The Android
# client renders the two lists side by side and the user records a judgement.

class SearchByClipRequest(BaseModel):
    video_id: str = Field(min_length=1)
    start: float = Field(ge=0)
    end: float = Field(gt=0)
    top_k: int = Field(default=10, ge=1, le=50)


class SearchByClipResponse(BaseModel):
    query_video_id: str
    query_start: float
    query_end: float
    clip_hits: list[SearchHitOut]
    vjepa_hits: list[SearchHitOut]
    vjepa_available: bool


class JudgementRequest(BaseModel):
    """User's verdict on a side-by-side comparison.

    `shown_*_hits` are the segment ids the client actually displayed
    (`"{video_id}:{segment_index}"`) — kept so we can replay later which
    items were on screen at the moment of judgement.
    """
    query_video_id: str
    query_start: float
    query_end: float
    winner: str = Field(pattern="^(clip|vjepa|tie|neither)$")
    shown_clip_hits: list[str] = Field(default_factory=list)
    shown_vjepa_hits: list[str] = Field(default_factory=list)
    note: str | None = Field(default=None, max_length=1000)


class JudgementResponse(BaseModel):
    recorded: bool
    judgement_count: int
