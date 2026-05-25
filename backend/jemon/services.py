"""Application services: dependency wiring + the worker that processes uploads."""

from __future__ import annotations

import asyncio
import logging
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path

from sqlalchemy import select

from .config import Settings, get_settings
from .db import JobStatus, Video, get_sessionmaker
from .embedder import Embedder, build_embedder
from .errors import EmbedderError, SegmentationError
from .pipeline import index_video
from .reranker import Reranker, build_reranker
from .vectors import VectorStore

log = logging.getLogger(__name__)


@dataclass
class AppContext:
    settings: Settings
    embedder: Embedder
    vector_store: VectorStore
    rerank_embedder: Embedder | None = None
    rerank_vector_store: VectorStore | None = None
    reranker: Reranker | None = None


_context: AppContext | None = None


def get_context() -> AppContext:
    global _context
    if _context is None:
        s = get_settings()
        rerank_emb: Embedder | None = None
        rerank_vs: VectorStore | None = None
        reranker: Reranker | None = None
        if s.rerank_backend != "none":
            rerank_emb = build_embedder(
                s.rerank_backend,
                s.vjepa_model_name if s.rerank_backend == "vjepa" else "",
            )
            rerank_vs = VectorStore(s.chroma_dir, s.rerank_collection)
            reranker = build_reranker(s.rerank_backend, rerank_vs)
        _context = AppContext(
            settings=s,
            embedder=build_embedder(s.embedder_backend, s.clip_model_name),
            vector_store=VectorStore(s.chroma_dir, s.vector_collection),
            rerank_embedder=rerank_emb,
            rerank_vector_store=rerank_vs,
            reranker=reranker,
        )
    return _context


def set_context_for_tests(ctx: AppContext) -> None:
    global _context
    _context = ctx


def clear_context_for_tests() -> None:
    global _context
    _context = None


class JobQueue:
    """In-process FIFO queue of video_ids waiting to be indexed.

    A single asyncio worker drains it. We use asyncio.Queue so the API can
    enqueue from request handlers without blocking. For multi-process setups,
    swap this for Redis/RQ — see docs/architecture.md.
    """

    def __init__(self) -> None:
        self._queue: asyncio.Queue[str] = asyncio.Queue()
        self._task: asyncio.Task[None] | None = None
        self._stopping = False

    def start(self) -> None:
        if self._task is None or self._task.done():
            self._stopping = False
            self._task = asyncio.create_task(self._run(), name="jemon-indexer")

    async def stop(self) -> None:
        self._stopping = True
        if self._task is not None:
            self._task.cancel()
            try:
                await self._task
            except (asyncio.CancelledError, Exception):
                pass
            self._task = None

    async def enqueue(self, video_id: str) -> None:
        await self._queue.put(video_id)

    async def wait_idle(self, timeout: float = 30.0) -> None:
        """Block until the queue is empty AND no job is mid-flight. Test helper."""
        deadline = asyncio.get_event_loop().time() + timeout
        while self._queue.qsize() > 0 or self._busy:
            if asyncio.get_event_loop().time() > deadline:
                raise TimeoutError("wait_idle timed out")
            await asyncio.sleep(0.05)

    _busy: bool = False

    async def _run(self) -> None:
        while not self._stopping:
            try:
                video_id = await self._queue.get()
            except asyncio.CancelledError:
                return
            self._busy = True
            try:
                await _process_one(video_id)
            except Exception as exc:  # last-line defense; never let the worker die
                log.exception("worker crashed on %s: %s", video_id, exc)
            finally:
                self._busy = False
                self._queue.task_done()


_queue: JobQueue | None = None


def get_job_queue() -> JobQueue:
    global _queue
    if _queue is None:
        _queue = JobQueue()
    return _queue


def reset_job_queue_for_tests() -> None:
    global _queue
    _queue = None


async def _process_one(video_id: str) -> None:
    """Run the pipeline for a single video and update its DB row."""
    ctx = get_context()
    sm = get_sessionmaker()

    async with sm() as session:
        video = await session.get(Video, video_id)
        if video is None:
            log.warning("worker: video %s not in DB", video_id)
            return
        video.status = JobStatus.PROCESSING
        video.error_message = None
        await session.commit()

    # Run the (sync, CPU-bound) pipeline off the event loop.
    def _run() -> tuple[bool, str, float, int, str | None]:
        try:
            result = index_video(
                video_id=video_id,
                video_path=Path(_get_storage_path_sync(video_id)),
                settings=ctx.settings,
                embedder=ctx.embedder,
                vector_store=ctx.vector_store,
                thumbnails_dir=ctx.settings.thumbnails_dir,
                rerank_embedder=ctx.rerank_embedder,
                rerank_vector_store=ctx.rerank_vector_store,
            )
        except SegmentationError as exc:
            return False, f"segmentation failed: {exc}", 0.0, 0, None
        except EmbedderError as exc:
            return False, f"embedder failed: {exc}", 0.0, 0, None
        except Exception as exc:  # pragma: no cover - defensive
            return False, f"unexpected error: {exc}", 0.0, 0, None
        thumb = str(result.thumbnail_path) if result.thumbnail_path else None
        return True, "", result.duration, result.segment_count, thumb

    ok, err, duration, segments, thumb = await asyncio.to_thread(_run)

    async with sm() as session:
        video = await session.get(Video, video_id)
        if video is None:
            return
        if ok:
            video.status = JobStatus.READY
            video.duration_seconds = duration
            video.segment_count = segments
            video.thumbnail_path = thumb
            video.error_message = None
        else:
            video.status = JobStatus.FAILED
            video.error_message = err
        video.updated_at = datetime.now(timezone.utc)
        await session.commit()


def _get_storage_path_sync(video_id: str) -> str:
    """Look up the storage path for a video synchronously.

    Called from a worker thread. Uses a fresh sync connection to avoid mixing
    with the asyncio session.
    """
    # We stored the storage_path in the row when the upload was accepted; the
    # async loop already committed before enqueueing. Re-read here via async,
    # blocking the thread until done.
    import sqlite3

    db_path = get_settings().db_path
    con = sqlite3.connect(str(db_path))
    try:
        cur = con.execute("SELECT storage_path FROM videos WHERE id = ?", (video_id,))
        row = cur.fetchone()
        if row is None:
            raise RuntimeError(f"video {video_id} missing from DB")
        return str(row[0])
    finally:
        con.close()


async def list_videos() -> list[Video]:
    sm = get_sessionmaker()
    async with sm() as session:
        result = await session.execute(select(Video).order_by(Video.created_at.desc()))
        return list(result.scalars().all())
