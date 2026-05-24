"""Application configuration loaded from environment variables."""

from __future__ import annotations

from pathlib import Path
from typing import Literal

from pydantic import Field
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_prefix="JEMON_",
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    data_dir: Path = Field(default=Path("./data"))
    """Root directory for SQLite DB, uploads, thumbnails, and Chroma store."""

    max_upload_mb: int = 500
    """Reject uploads larger than this (in megabytes)."""

    allowed_video_types: tuple[str, ...] = (
        "video/mp4",
        "video/quicktime",
        "video/x-matroska",
        "video/webm",
        "video/x-msvideo",
    )

    segment_seconds: float = 4.0
    """Length of each video window we embed."""

    segment_stride: float = 2.0
    """Stride between consecutive windows (overlap = segment_seconds - segment_stride)."""

    frames_per_segment: int = 4
    """Number of frames sampled inside each window."""

    embedder_backend: Literal["clip", "fake"] = "clip"
    """Which embedder to use. 'fake' is deterministic and CPU-cheap, for tests/CI."""

    clip_model_name: str = "openai/clip-vit-base-patch32"
    """HuggingFace model identifier when embedder_backend='clip'."""

    embedding_dim: int = 512
    """Dimensionality the embedder produces. Must match the backend in use."""

    vector_collection: str = "moments"
    """Name of the Chroma collection."""

    api_host: str = "0.0.0.0"
    api_port: int = 8000
    api_cors_origins: tuple[str, ...] = ("*",)

    @property
    def db_path(self) -> Path:
        return self.data_dir / "jemon.db"

    @property
    def uploads_dir(self) -> Path:
        return self.data_dir / "uploads"

    @property
    def thumbnails_dir(self) -> Path:
        return self.data_dir / "thumbnails"

    @property
    def chroma_dir(self) -> Path:
        return self.data_dir / "chroma"

    def ensure_dirs(self) -> None:
        for d in (self.data_dir, self.uploads_dir, self.thumbnails_dir, self.chroma_dir):
            d.mkdir(parents=True, exist_ok=True)


_settings: Settings | None = None


def get_settings() -> Settings:
    global _settings
    if _settings is None:
        _settings = Settings()
        _settings.ensure_dirs()
    return _settings


def reset_settings_for_tests(new_settings: Settings) -> None:
    """Replace the singleton (test-only)."""
    global _settings
    new_settings.ensure_dirs()
    _settings = new_settings
