"""Command-line entrypoint: `jemon serve` and `jemon index <path>`."""

from __future__ import annotations

import argparse
import asyncio
import sys
import uuid
from pathlib import Path

from .config import get_settings
from .db import JobStatus, Video, get_sessionmaker, init_db
from .services import get_context, get_job_queue


def _serve(host: str, port: int) -> None:
    import uvicorn

    uvicorn.run("jemon.main:app", host=host, port=port, reload=False)


async def _index_one(path: Path) -> int:
    if not path.exists():
        print(f"error: {path} does not exist", file=sys.stderr)
        return 2
    await init_db()
    settings = get_settings()
    video_id = uuid.uuid4().hex
    dest = settings.uploads_dir / f"{video_id}{path.suffix.lower()}"
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_bytes(path.read_bytes())

    sm = get_sessionmaker()
    async with sm() as session:
        session.add(
            Video(
                id=video_id,
                filename=path.name,
                content_type="video/mp4",
                size_bytes=dest.stat().st_size,
                storage_path=str(dest),
                status=JobStatus.PENDING,
            )
        )
        await session.commit()

    queue = get_job_queue()
    queue.start()
    await queue.enqueue(video_id)
    print(f"enqueued {path.name} as {video_id}")
    await queue.wait_idle(timeout=600)

    async with sm() as session:
        v = await session.get(Video, video_id)
    if v is None:
        print("error: video disappeared from DB", file=sys.stderr)
        return 1
    print(f"status={v.status.value} segments={v.segment_count} error={v.error_message or '-'}")
    return 0 if v.status == JobStatus.READY else 1


def _index(path: str) -> int:
    return asyncio.run(_index_one(Path(path)))


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="jemon")
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_serve = sub.add_parser("serve", help="Run the HTTP API")
    p_serve.add_argument("--host", default=None)
    p_serve.add_argument("--port", type=int, default=None)

    p_index = sub.add_parser("index", help="Index a local video file")
    p_index.add_argument("path")

    sub.add_parser("info", help="Show config and stats")

    args = parser.parse_args(argv)
    settings = get_settings()

    if args.cmd == "serve":
        _serve(args.host or settings.api_host, args.port or settings.api_port)
        return 0
    if args.cmd == "index":
        return _index(args.path)
    if args.cmd == "info":
        ctx = get_context()
        print(f"data_dir       = {settings.data_dir}")
        print(f"embedder       = {settings.embedder_backend}")
        print(f"segment_seconds= {settings.segment_seconds}")
        print(f"segment_stride = {settings.segment_stride}")
        print(f"vectors        = {ctx.vector_store.count()}")
        return 0
    return 1


if __name__ == "__main__":  # pragma: no cover
    sys.exit(main())
