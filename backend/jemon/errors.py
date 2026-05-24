"""Domain-level exceptions. API layer maps these to HTTP responses."""

from __future__ import annotations


class JemonError(Exception):
    """Base class for application errors."""


class NotFoundError(JemonError):
    """Resource does not exist."""


class ValidationError(JemonError):
    """Input failed validation."""


class UnsupportedMediaError(ValidationError):
    """Uploaded media type or extension is not allowed."""


class StorageError(JemonError):
    """Persisting or reading a stored object failed."""


class EmbedderError(JemonError):
    """The embedding backend failed. Treated as non-fatal for the job."""


class SegmentationError(JemonError):
    """ffmpeg failed to decode or extract frames."""
