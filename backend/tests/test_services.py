"""Tests for the worker queue and DB-side service logic."""

from __future__ import annotations

from pathlib import Path


async def _enqueue_and_wait(video_id: str) -> None:
    from jemon.services import get_job_queue
    q = get_job_queue()
    q.start()
    await q.enqueue(video_id)
    await q.wait_idle(timeout=60)


async def test_worker_marks_video_ready(tiny_video: Path):
    from jemon.db import JobStatus, Video, get_sessionmaker, init_db
    await init_db()

    sm = get_sessionmaker()
    async with sm() as session:
        session.add(Video(
            id="abc",
            filename="x.mp4",
            content_type="video/mp4",
            size_bytes=tiny_video.stat().st_size,
            storage_path=str(tiny_video),
            status=JobStatus.PENDING,
        ))
        await session.commit()

    await _enqueue_and_wait("abc")

    async with sm() as session:
        v = await session.get(Video, "abc")
    assert v is not None
    assert v.status == JobStatus.READY
    assert v.segment_count >= 1
    assert v.error_message is None


async def test_worker_marks_failed_on_bad_video(tmp_path: Path):
    from jemon.db import JobStatus, Video, get_sessionmaker, init_db
    await init_db()

    bad = tmp_path / "broken.mp4"
    bad.write_bytes(b"not actually a video")
    sm = get_sessionmaker()
    async with sm() as session:
        session.add(Video(
            id="bad",
            filename="bad.mp4",
            content_type="video/mp4",
            size_bytes=bad.stat().st_size,
            storage_path=str(bad),
            status=JobStatus.PENDING,
        ))
        await session.commit()

    await _enqueue_and_wait("bad")

    async with sm() as session:
        v = await session.get(Video, "bad")
    assert v is not None
    assert v.status == JobStatus.FAILED
    assert v.error_message and "segmentation" in v.error_message.lower()


async def test_worker_survives_missing_db_row():
    """Enqueueing an unknown id must not crash the worker."""
    from jemon.db import init_db
    from jemon.services import get_job_queue
    await init_db()

    q = get_job_queue()
    q.start()
    await q.enqueue("does-not-exist")
    await q.wait_idle(timeout=10)
    # If we got here without raising, the worker survived.
    assert True
