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
