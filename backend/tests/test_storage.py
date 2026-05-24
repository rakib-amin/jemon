import io
from pathlib import Path

import pytest

from jemon.errors import StorageError
from jemon.storage import LocalStorage


def test_save_and_open_roundtrip(tmp_path: Path):
    store = LocalStorage(tmp_path / "blobs")
    data = b"hello jemon"
    out = store.save("a.bin", io.BytesIO(data))
    assert out.exists()
    with store.open("a.bin") as f:
        assert f.read() == data


def test_save_creates_subdirs(tmp_path: Path):
    store = LocalStorage(tmp_path / "blobs")
    out = store.save("nested/deep/file.bin", io.BytesIO(b"x"))
    assert out.exists()
    assert out.parent == tmp_path / "blobs" / "nested" / "deep"


def test_delete_and_exists(tmp_path: Path):
    store = LocalStorage(tmp_path / "blobs")
    store.save("a.bin", io.BytesIO(b"x"))
    assert store.exists("a.bin")
    store.delete("a.bin")
    assert not store.exists("a.bin")
    # Idempotent delete.
    store.delete("a.bin")


def test_open_missing_raises(tmp_path: Path):
    store = LocalStorage(tmp_path / "blobs")
    with pytest.raises(StorageError):
        store.open("missing.bin")


def test_path_traversal_blocked(tmp_path: Path):
    store = LocalStorage(tmp_path / "blobs")
    with pytest.raises(StorageError):
        store.save("../../escape.bin", io.BytesIO(b"x"))


def test_exists_returns_false_on_traversal(tmp_path: Path):
    store = LocalStorage(tmp_path / "blobs")
    assert store.exists("../escape.bin") is False
