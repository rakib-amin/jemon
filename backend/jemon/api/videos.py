"""Video upload, listing, streaming, and deletion endpoints."""

from __future__ import annotations

import logging
import uuid
from collections.abc import Iterator

from fastapi import APIRouter, File, HTTPException, Request, UploadFile
from fastapi.responses import FileResponse, StreamingResponse
from sqlalchemy import select

from ..config import get_settings
from ..db import JobStatus, Video, get_sessionmaker
from ..errors import StorageError
from ..schemas import SegmentListOut, SegmentOut, UploadResponse, VideoOut
from ..services import get_context, get_job_queue
from ..storage import get_uploads_storage

router = APIRouter(prefix="/videos", tags=["videos"])
log = logging.getLogger(__name__)

CHUNK_SIZE = 1024 * 1024  # 1 MiB streaming chunks


def _to_out(video: Video, request: Request) -> VideoOut:
    base = str(request.base_url).rstrip("/")
    thumb_url = f"{base}/videos/{video.id}/thumbnail" if video.thumbnail_path else None
    stream_url = f"{base}/videos/{video.id}/stream"
    return VideoOut(
        id=video.id,
        filename=video.filename,
        content_type=video.content_type,
        size_bytes=video.size_bytes,
        duration_seconds=video.duration_seconds,
        status=video.status,
        error_message=video.error_message,
        segment_count=video.segment_count,
        thumbnail_url=thumb_url,
        stream_url=stream_url,
        created_at=video.created_at,
        updated_at=video.updated_at,
    )


@router.post("", response_model=UploadResponse, status_code=202)
async def upload_video(
    request: Request,
    file: UploadFile = File(...),  # noqa: B008 - FastAPI dependency pattern
) -> UploadResponse:
    settings = get_settings()

    if file.content_type not in settings.allowed_video_types:
        raise HTTPException(
            status_code=415,
            detail=f"Unsupported media type: {file.content_type!r}. "
            f"Allowed: {sorted(settings.allowed_video_types)}",
        )

    video_id = uuid.uuid4().hex
    suffix = ""
    if file.filename and "." in file.filename:
        suffix = "." + file.filename.rsplit(".", 1)[-1].lower()
        # Conservative extension check (don't trust client mime).
        if any(c in suffix for c in "/\\"):
            suffix = ""
    key = f"{video_id}{suffix}"

    storage = get_uploads_storage(settings)
    max_bytes = settings.max_upload_mb * 1024 * 1024

    # Stream upload to disk with a size cap so a hostile client can't fill the disk.
    dest_path = storage.path(key)
    dest_path.parent.mkdir(parents=True, exist_ok=True)
    size = 0
    try:
        with dest_path.open("wb") as out:
            while True:
                chunk = await file.read(CHUNK_SIZE)
                if not chunk:
                    break
                size += len(chunk)
                if size > max_bytes:
                    out.close()
                    dest_path.unlink(missing_ok=True)
                    raise HTTPException(
                        status_code=413,
                        detail=f"Upload exceeds {settings.max_upload_mb} MB limit",
                    )
                out.write(chunk)
    except HTTPException:
        raise
    except StorageError as exc:
        raise HTTPException(status_code=500, detail=str(exc)) from exc
    finally:
        await file.close()

    if size == 0:
        dest_path.unlink(missing_ok=True)
        raise HTTPException(status_code=400, detail="Empty upload")

    sm = get_sessionmaker()
    async with sm() as session:
        video = Video(
            id=video_id,
            filename=file.filename or "upload.bin",
            content_type=file.content_type or "application/octet-stream",
            size_bytes=size,
            storage_path=str(dest_path),
            status=JobStatus.PENDING,
        )
        session.add(video)
        await session.commit()

    queue = get_job_queue()
    queue.start()
    await queue.enqueue(video_id)

    base = str(request.base_url).rstrip("/")
    return UploadResponse(
        video_id=video_id,
        status=JobStatus.PENDING,
        status_url=f"{base}/jobs/{video_id}",
    )


@router.get("", response_model=list[VideoOut])
async def list_videos_endpoint(request: Request) -> list[VideoOut]:
    sm = get_sessionmaker()
    async with sm() as session:
        result = await session.execute(select(Video).order_by(Video.created_at.desc()))
        videos = list(result.scalars().all())
    return [_to_out(v, request) for v in videos]


@router.get("/{video_id}", response_model=VideoOut)
async def get_video(video_id: str, request: Request) -> VideoOut:
    sm = get_sessionmaker()
    async with sm() as session:
        video = await session.get(Video, video_id)
    if video is None:
        raise HTTPException(status_code=404, detail="Video not found")
    return _to_out(video, request)


@router.delete("/{video_id}", status_code=204)
async def delete_video(video_id: str) -> None:
    settings = get_settings()
    sm = get_sessionmaker()
    async with sm() as session:
        video = await session.get(Video, video_id)
        if video is None:
            raise HTTPException(status_code=404, detail="Video not found")
        # Drop vectors first so a partial failure doesn't leave dangling rows.
        try:
            get_context().vector_store.delete_video(video_id)
        except Exception as exc:
            log.warning("vector delete failed for %s: %s", video_id, exc)

        try:
            from pathlib import Path
            p = Path(video.storage_path)
            if p.exists():
                p.unlink()
            if video.thumbnail_path:
                tp = Path(video.thumbnail_path)
                if tp.exists():
                    tp.unlink()
        except OSError as exc:
            log.warning("file delete failed for %s: %s", video_id, exc)

        await session.delete(video)
        await session.commit()
    _ = settings  # keep linter happy


@router.get("/{video_id}/segments", response_model=SegmentListOut)
async def list_segments(video_id: str, request: Request) -> SegmentListOut:
    """List every indexed segment for a video, ordered by index."""
    sm = get_sessionmaker()
    async with sm() as session:
        video = await session.get(Video, video_id)
    if video is None:
        raise HTTPException(status_code=404, detail="Video not found")

    base = str(request.base_url).rstrip("/")
    thumb_url = f"{base}/videos/{video.id}/thumbnail" if video.thumbnail_path else None

    raw = get_context().vector_store.list_segments(video_id)
    segments = [
        SegmentOut(
            video_id=s.video_id,
            segment_index=s.segment_index,
            start=s.start,
            end=s.end,
            thumbnail_url=thumb_url,
        )
        for s in raw
    ]
    return SegmentListOut(video_id=video_id, segments=segments)


@router.get("/{video_id}/thumbnail")
async def get_thumbnail(video_id: str) -> FileResponse:
    sm = get_sessionmaker()
    async with sm() as session:
        video = await session.get(Video, video_id)
    if video is None or not video.thumbnail_path:
        raise HTTPException(status_code=404, detail="Thumbnail not available")
    from pathlib import Path
    p = Path(video.thumbnail_path)
    if not p.exists():
        raise HTTPException(status_code=404, detail="Thumbnail file missing")
    return FileResponse(str(p), media_type="image/jpeg")


@router.get("/{video_id}/stream")
async def stream_video(video_id: str, request: Request) -> StreamingResponse:
    """Serve the raw video with HTTP range support for ExoPlayer seek."""
    sm = get_sessionmaker()
    async with sm() as session:
        video = await session.get(Video, video_id)
    if video is None:
        raise HTTPException(status_code=404, detail="Video not found")

    from pathlib import Path
    path = Path(video.storage_path)
    if not path.exists():
        raise HTTPException(status_code=404, detail="Video file missing")

    file_size = path.stat().st_size
    range_header = request.headers.get("range")

    if range_header is None:
        def full() -> Iterator[bytes]:
            with path.open("rb") as f:
                while chunk := f.read(CHUNK_SIZE):
                    yield chunk

        return StreamingResponse(
            full(),
            media_type=video.content_type,
            headers={
                "Accept-Ranges": "bytes",
                "Content-Length": str(file_size),
            },
        )

    # Parse "bytes=START-END"
    try:
        units, rng = range_header.split("=", 1)
        if units.strip().lower() != "bytes":
            raise ValueError("only 'bytes' ranges supported")
        start_s, end_s = rng.split("-", 1)
        start = int(start_s) if start_s else 0
        end = int(end_s) if end_s else file_size - 1
    except (ValueError, IndexError) as exc:
        raise HTTPException(status_code=400, detail=f"Bad Range header: {exc}") from exc

    if start < 0 or end >= file_size or start > end:
        raise HTTPException(status_code=416, detail="Range not satisfiable")

    length = end - start + 1

    def ranged() -> Iterator[bytes]:
        with path.open("rb") as f:
            f.seek(start)
            remaining = length
            while remaining > 0:
                chunk = f.read(min(CHUNK_SIZE, remaining))
                if not chunk:
                    break
                remaining -= len(chunk)
                yield chunk

    return StreamingResponse(
        ranged(),
        status_code=206,
        media_type=video.content_type,
        headers={
            "Accept-Ranges": "bytes",
            "Content-Range": f"bytes {start}-{end}/{file_size}",
            "Content-Length": str(length),
        },
    )


__all__ = ["_to_out", "router"]
