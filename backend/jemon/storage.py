"""Pluggable object storage.

The local backend writes to disk under settings.uploads_dir. The interface
matches what an S3/R2 backend would need so callers don't depend on disk.
"""

from __future__ import annotations

import shutil
from abc import ABC, abstractmethod
from pathlib import Path
from typing import BinaryIO

from .config import Settings
from .errors import StorageError


class Storage(ABC):
    @abstractmethod
    def save(self, key: str, fileobj: BinaryIO) -> Path: ...

    @abstractmethod
    def open(self, key: str) -> BinaryIO: ...

    @abstractmethod
    def path(self, key: str) -> Path: ...

    @abstractmethod
    def delete(self, key: str) -> None: ...

    @abstractmethod
    def exists(self, key: str) -> bool: ...


class LocalStorage(Storage):
    def __init__(self, root: Path) -> None:
        self.root = root
        self.root.mkdir(parents=True, exist_ok=True)

    def _full(self, key: str) -> Path:
        # Prevent path traversal: resolve and ensure under root.
        candidate = (self.root / key).resolve()
        root_resolved = self.root.resolve()
        if root_resolved not in candidate.parents and candidate != root_resolved:
            raise StorageError(f"Refusing to access path outside storage root: {key}")
        return candidate

    def save(self, key: str, fileobj: BinaryIO) -> Path:
        dest = self._full(key)
        dest.parent.mkdir(parents=True, exist_ok=True)
        try:
            with dest.open("wb") as out:
                shutil.copyfileobj(fileobj, out)
        except OSError as exc:
            raise StorageError(f"Failed to write {key}: {exc}") from exc
        return dest

    def open(self, key: str) -> BinaryIO:
        p = self._full(key)
        if not p.exists():
            raise StorageError(f"Object not found: {key}")
        return p.open("rb")

    def path(self, key: str) -> Path:
        return self._full(key)

    def delete(self, key: str) -> None:
        p = self._full(key)
        if p.exists():
            try:
                p.unlink()
            except OSError as exc:
                raise StorageError(f"Failed to delete {key}: {exc}") from exc

    def exists(self, key: str) -> bool:
        try:
            return self._full(key).exists()
        except StorageError:
            return False


def get_uploads_storage(settings: Settings) -> Storage:
    return LocalStorage(settings.uploads_dir)


def get_thumbnails_storage(settings: Settings) -> Storage:
    return LocalStorage(settings.thumbnails_dir)
