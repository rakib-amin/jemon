"""Shared pytest fixtures.

The whole suite runs against the FakeEmbedder by default so CI does not need
GPUs or model downloads. Tests that exercise real CLIP must opt in with the
@pytest.mark.slow marker and set JEMON_EMBEDDER_BACKEND=clip locally.
"""

from __future__ import annotations

import os
import shutil
import subprocess
from collections.abc import AsyncIterator, Iterator
from pathlib import Path

import pytest


# We must configure the settings BEFORE any jemon module reads them.
@pytest.fixture(autouse=True)
def _configure_env(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> Iterator[None]:
    monkeypatch.setenv("JEMON_DATA_DIR", str(tmp_path / "data"))
    monkeypatch.setenv("JEMON_EMBEDDER_BACKEND", os.environ.get("JEMON_EMBEDDER_BACKEND", "fake"))
    monkeypatch.setenv("JEMON_SEGMENT_SECONDS", "1.0")
    monkeypatch.setenv("JEMON_SEGMENT_STRIDE", "1.0")
    monkeypatch.setenv("JEMON_FRAMES_PER_SEGMENT", "2")
    monkeypatch.setenv("JEMON_RERANK_FRAMES_PER_SEGMENT", "2")
    monkeypatch.setenv("JEMON_MAX_UPLOAD_MB", "50")

    # Force settings + services to rebuild against the new env on every test.
    from jemon import config, services

    config._settings = None
    services.clear_context_for_tests()
    services.reset_job_queue_for_tests()

    # Rebuild the SQLAlchemy engine against the new DB path.
    from jemon import db as db_mod
    db_mod._engine = None
    db_mod._sessionmaker = None
    yield


@pytest.fixture
async def initialized_db() -> AsyncIterator[None]:
    from jemon.db import init_db
    await init_db()
    yield


@pytest.fixture
def has_ffmpeg() -> bool:
    return shutil.which("ffmpeg") is not None and shutil.which("ffprobe") is not None


@pytest.fixture
def tiny_video(tmp_path: Path, has_ffmpeg: bool) -> Path:
    """Generate a 3-second 64x64 test video via ffmpeg's testsrc filter."""
    if not has_ffmpeg:
        pytest.skip("ffmpeg not available")
    out = tmp_path / "tiny.mp4"
    cmd = [
        "ffmpeg",
        "-y",
        "-loglevel", "error",
        "-f", "lavfi",
        "-i", "testsrc=duration=3:size=64x64:rate=10",
        "-pix_fmt", "yuv420p",
        "-c:v", "libx264",
        "-preset", "ultrafast",
        str(out),
    ]
    subprocess.run(cmd, check=True, capture_output=True, timeout=60)
    assert out.exists() and out.stat().st_size > 0
    return out


@pytest.fixture
def red_video(tmp_path: Path, has_ffmpeg: bool) -> Path:
    """A solid red 2-second video. Used to verify different content → different vectors."""
    if not has_ffmpeg:
        pytest.skip("ffmpeg not available")
    out = tmp_path / "red.mp4"
    cmd = [
        "ffmpeg",
        "-y",
        "-loglevel", "error",
        "-f", "lavfi",
        "-i", "color=color=red:size=64x64:duration=2:rate=10",
        "-pix_fmt", "yuv420p",
        "-c:v", "libx264",
        "-preset", "ultrafast",
        str(out),
    ]
    subprocess.run(cmd, check=True, capture_output=True, timeout=60)
    return out


@pytest.fixture
async def api_client() -> AsyncIterator:
    """An httpx AsyncClient bound to the FastAPI app via ASGI transport."""
    import httpx

    from jemon.db import init_db
    from jemon.main import create_app

    await init_db()
    app = create_app()
    transport = httpx.ASGITransport(app=app)
    async with httpx.AsyncClient(transport=transport, base_url="http://testserver") as client:
        # Manually start/stop the lifespan since ASGITransport doesn't do it by default.
        async with app.router.lifespan_context(app):
            yield client


def pytest_collection_modifyitems(config: pytest.Config, items: list[pytest.Item]) -> None:
    """Skip @slow tests unless --run-slow is given."""
    if config.getoption("--run-slow", default=False):
        return
    skip_slow = pytest.mark.skip(reason="needs --run-slow (loads ML models)")
    for item in items:
        if "slow" in item.keywords:
            item.add_marker(skip_slow)


def pytest_addoption(parser: pytest.Parser) -> None:
    parser.addoption(
        "--run-slow", action="store_true", default=False,
        help="Run @pytest.mark.slow tests (downloads CLIP).",
    )
