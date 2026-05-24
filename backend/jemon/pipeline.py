"""End-to-end indexing pipeline: probe → segment → embed → store.

A pipeline run is idempotent per video_id: existing vectors are deleted
before reindexing, so re-running on the same upload produces the same state.
"""

from __future__ import annotations

import logging
from dataclasses import dataclass
from pathlib import Path

from .config import Settings
from .embedder import Embedder
from .errors import EmbedderError, SegmentationError
from .segmenter import (
    VideoInfo,
    extract_thumbnail,
    iter_segments,
    probe,
)
from .vectors import VectorStore

log = logging.getLogger(__name__)


@dataclass(frozen=True)
class IndexResult:
    video_id: str
    duration: float
    segment_count: int
    failed_segments: int
    thumbnail_path: Path | None


def index_video(
    *,
    video_id: str,
    video_path: Path,
    settings: Settings,
    embedder: Embedder,
    vector_store: VectorStore,
    thumbnails_dir: Path,
) -> IndexResult:
    """Index a video file end-to-end.

    Raises:
        SegmentationError: if ffprobe/ffmpeg fail. Indexing has not started.
        ValueError: on programmer error in config.

    Embedder failures on individual segments are logged and counted but do
    not abort the run, so a corrupt frame doesn't lose the rest of the video.
    """
    info: VideoInfo = probe(video_path)
    if info.duration <= 0:
        raise SegmentationError(f"Video {video_id} has non-positive duration")

    # Thumbnail is best-effort: failing here is not fatal for search.
    thumb_path: Path | None = None
    thumb_dest = thumbnails_dir / f"{video_id}.jpg"
    try:
        thumb_at = min(1.0, info.duration / 2.0)
        thumb_path = extract_thumbnail(video_path, thumb_dest, at=thumb_at)
    except SegmentationError as exc:
        log.warning("thumbnail failed for %s: %s", video_id, exc)
        thumb_path = None

    # Clear any prior indexing for this video so re-indexing is idempotent.
    vector_store.delete_video(video_id)

    segment_indices: list[int] = []
    embeddings = []
    starts: list[float] = []
    ends: list[float] = []
    failed = 0

    for segment in iter_segments(
        video_path,
        info.duration,
        settings.segment_seconds,
        settings.segment_stride,
        settings.frames_per_segment,
    ):
        try:
            vec = embedder.embed_frames(segment.frames)
        except EmbedderError as exc:
            failed += 1
            log.warning(
                "embedder failed for %s segment %d (%.2f-%.2f): %s",
                video_id, segment.index, segment.start, segment.end, exc,
            )
            continue
        segment_indices.append(segment.index)
        embeddings.append(vec)
        starts.append(segment.start)
        ends.append(segment.end)

    if segment_indices:
        vector_store.upsert_segments(
            video_id=video_id,
            segment_indices=segment_indices,
            embeddings=embeddings,
            starts=starts,
            ends=ends,
        )

    return IndexResult(
        video_id=video_id,
        duration=info.duration,
        segment_count=len(segment_indices),
        failed_segments=failed,
        thumbnail_path=thumb_path,
    )
