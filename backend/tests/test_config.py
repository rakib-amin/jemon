from pathlib import Path

from jemon.config import Settings, get_settings


def test_settings_load_from_env(tmp_path: Path, monkeypatch):
    monkeypatch.setenv("JEMON_DATA_DIR", str(tmp_path / "x"))
    monkeypatch.setenv("JEMON_EMBEDDER_BACKEND", "fake")
    from jemon import config
    config._settings = None
    s = get_settings()
    assert s.data_dir == tmp_path / "x"
    assert s.embedder_backend == "fake"
    assert s.uploads_dir.exists()
    assert s.thumbnails_dir.exists()
    assert s.chroma_dir.exists()


def test_settings_defaults_are_sensible():
    s = Settings(data_dir=Path("/tmp/jemon_test_defaults"))
    assert s.segment_seconds > 0
    assert s.segment_stride > 0
    assert s.frames_per_segment >= 1
    assert s.max_upload_mb > 0
    assert s.embedding_dim > 0
