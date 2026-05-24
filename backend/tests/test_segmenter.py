from pathlib import Path

import pytest

from jemon.errors import SegmentationError
from jemon.segmenter import (
    extract_frames,
    extract_thumbnail,
    plan_segments,
    probe,
)


def test_plan_segments_covers_duration():
    windows = plan_segments(duration=10.0, window=4.0, stride=2.0)
    assert windows[0] == (0.0, 4.0)
    assert windows[-1][1] == 10.0
    assert all(s < e for s, e in windows)


def test_plan_segments_short_video():
    windows = plan_segments(duration=1.5, window=4.0, stride=2.0)
    assert windows == [(0.0, 1.5)]


def test_plan_segments_zero_duration():
    assert plan_segments(duration=0.0, window=4.0, stride=2.0) == []


def test_plan_segments_invalid_params():
    with pytest.raises(SegmentationError):
        plan_segments(duration=5.0, window=0.0, stride=2.0)
    with pytest.raises(SegmentationError):
        plan_segments(duration=5.0, window=4.0, stride=-1.0)


def test_probe_missing_file_raises(tmp_path: Path):
    with pytest.raises(SegmentationError):
        probe(tmp_path / "does-not-exist.mp4")


def test_probe_returns_duration(tiny_video: Path):
    info = probe(tiny_video)
    assert 2.5 < info.duration < 3.5
    assert info.width == 64
    assert info.height == 64


def test_extract_frames_returns_pil_images(tiny_video: Path):
    frames = extract_frames(tiny_video, 0.0, 2.0, n_frames=3)
    assert len(frames) == 3
    for f in frames:
        assert f.mode == "RGB"
        assert f.size[0] > 0 and f.size[1] > 0


def test_extract_frames_invalid_window(tiny_video: Path):
    with pytest.raises(SegmentationError):
        extract_frames(tiny_video, 1.0, 1.0, n_frames=2)


def test_extract_frames_invalid_count(tiny_video: Path):
    with pytest.raises(SegmentationError):
        extract_frames(tiny_video, 0.0, 1.0, n_frames=0)


def test_extract_thumbnail(tiny_video: Path, tmp_path: Path):
    dest = tmp_path / "thumb.jpg"
    out = extract_thumbnail(tiny_video, dest, at=1.0)
    assert out.exists()
    assert out.stat().st_size > 0


def test_extract_thumbnail_bad_video(tmp_path: Path):
    bad = tmp_path / "broken.mp4"
    bad.write_bytes(b"not a video")
    with pytest.raises(SegmentationError):
        extract_thumbnail(bad, tmp_path / "out.jpg", at=0.5)
