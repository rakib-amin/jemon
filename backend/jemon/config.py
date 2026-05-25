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

    rerank_backend: Literal["none", "vjepa", "fake"] = "none"
    """Optional secondary embedder used to rerank primary hits.

    'none' disables rerank entirely. 'vjepa' adds Meta V-JEPA cohesion rerank:
    primary retriever (e.g. CLIP) fetches an over-sized candidate set, then
    V-JEPA re-scores by mutual visual similarity. 'fake' is a deterministic
    stand-in used only by the test suite.
    """

    vjepa_model_name: str = "facebook/vjepa2-vitl-fpc16-256"
    """HuggingFace model identifier for the V-JEPA reranker (fpc16 expects 16 frames)."""

    rerank_collection: str = "moments_rerank"
    """Chroma collection name for V-JEPA (rerank) vectors. Parallel to vector_collection."""

    rerank_frames_per_segment: int = 16
    """Frames sampled per segment when rerank is enabled.

    V-JEPA 2 fpc16 expects 16; we sample max(frames_per_segment, this) and feed
    the same frames to both primary and rerank embedders.
    """

    rerank_overfetch: int = 5
    """Pull `top_k * rerank_overfetch` candidates from primary retrieval before reranking."""

    rerank_alpha: float = 0.5
    """Blend factor for final score: alpha * primary + (1 - alpha) * cohesion. Both terms are min-max normalised within the query, so 0.5 = equal weight."""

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
