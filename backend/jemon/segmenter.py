"""Video segmentation and frame extraction via ffmpeg.

We treat ffmpeg as an external process to avoid pulling PyAV. Failures are
wrapped in SegmentationError so the pipeline can mark a job FAILED cleanly.
"""

from __future__ import annotations

import json
import shutil
import subprocess
from dataclasses import dataclass
from pathlib import Path

from PIL import Image

from .errors import SegmentationError


@dataclass(frozen=True)
class VideoInfo:
    duration: float
    width: int
    height: int


@dataclass(frozen=True)
class Segment:
    index: int
    start: float
    end: float
    frames: list[Image.Image]

    @property
    def midpoint(self) -> float:
        return (self.start + self.end) / 2.0


def _require_ffmpeg() -> tuple[str, str]:
    ffmpeg = shutil.which("ffmpeg")
    ffprobe = shutil.which("ffprobe")
    if not ffmpeg or not ffprobe:
        raise SegmentationError(
            "ffmpeg/ffprobe not found on PATH. Install ffmpeg to process videos."
        )
    return ffmpeg, ffprobe


def probe(video_path: Path) -> VideoInfo:
    """Return duration/dimensions of a video file."""
    _, ffprobe = _require_ffmpeg()
    if not video_path.exists():
        raise SegmentationError(f"Video file does not exist: {video_path}")
    try:
        out = subprocess.run(
            [
                ffprobe,
                "-v", "error",
                "-print_format", "json",
                "-show_streams",
                "-show_format",
                str(video_path),
            ],
            check=True,
            capture_output=True,
            timeout=30,
        )
    except subprocess.CalledProcessError as exc:
        raise SegmentationError(
            f"ffprobe failed for {video_path.name}: {exc.stderr.decode(errors='replace')[:500]}"
        ) from exc
    except subprocess.TimeoutExpired as exc:
        raise SegmentationError(f"ffprobe timed out for {video_path.name}") from exc

    data = json.loads(out.stdout or b"{}")
    streams = data.get("streams", [])
    video_streams = [s for s in streams if s.get("codec_type") == "video"]
    if not video_streams:
        raise SegmentationError(f"No video stream found in {video_path.name}")
    vs = video_streams[0]
    duration_str = vs.get("duration") or data.get("format", {}).get("duration")
    if duration_str is None:
        raise SegmentationError(f"Could not determine duration for {video_path.name}")
    try:
        duration = float(duration_str)
    except (TypeError, ValueError) as exc:
        raise SegmentationError(f"Bad duration value: {duration_str!r}") from exc
    return VideoInfo(
        duration=duration,
        width=int(vs.get("width") or 0),
        height=int(vs.get("height") or 0),
    )


def plan_segments(duration: float, window: float, stride: float) -> list[tuple[float, float]]:
    """Compute (start, end) windows covering [0, duration].

    Always returns at least one segment for non-empty videos. Final segment is
    clamped to duration.
    """
    if duration <= 0:
        return []
    if window <= 0 or stride <= 0:
        raise SegmentationError("window and stride must both be positive")
    windows: list[tuple[float, float]] = []
    t = 0.0
    while t < duration:
        end = min(t + window, duration)
        windows.append((t, end))
        if end >= duration:
            break
        t += stride
    return windows


def extract_frames(
    video_path: Path,
    start: float,
    end: float,
    n_frames: int,
    max_side: int = 384,
) -> list[Image.Image]:
    """Decode `n_frames` evenly spaced frames from [start, end] as PIL images."""
    ffmpeg, _ = _require_ffmpeg()
    if n_frames <= 0:
        raise SegmentationError("n_frames must be > 0")
    if end <= start:
        raise SegmentationError(f"Invalid window: start={start}, end={end}")

    duration = end - start
    # Evenly spaced timestamps that avoid the boundary exactly.
    offsets = [start + duration * (i + 0.5) / n_frames for i in range(n_frames)]

    frames: list[Image.Image] = []
    for ts in offsets:
        try:
            proc = subprocess.run(
                [
                    ffmpeg,
                    "-loglevel", "error",
                    "-ss", f"{ts:.3f}",
                    "-i", str(video_path),
                    "-frames:v", "1",
                    "-vf", f"scale='min({max_side},iw)':'-2'",
                    "-f", "image2pipe",
                    "-vcodec", "mjpeg",
                    "-",
                ],
                check=True,
                capture_output=True,
                timeout=30,
            )
        except subprocess.CalledProcessError as exc:
            raise SegmentationError(
                f"ffmpeg frame extract failed at t={ts:.3f}: "
                f"{exc.stderr.decode(errors='replace')[:500]}"
            ) from exc
        except subprocess.TimeoutExpired as exc:
            raise SegmentationError(f"ffmpeg timed out at t={ts:.3f}") from exc

        if not proc.stdout:
            raise SegmentationError(f"Empty frame at t={ts:.3f}")
        try:
            import io
            img = Image.open(io.BytesIO(proc.stdout)).convert("RGB")
            img.load()
        except Exception as exc:
            raise SegmentationError(f"Failed to decode frame at t={ts:.3f}: {exc}") from exc
        frames.append(img)
    return frames


def extract_thumbnail(video_path: Path, dest: Path, at: float = 0.5, max_side: int = 320) -> Path:
    """Write a JPEG thumbnail captured at `at` seconds. Returns the destination path."""
    ffmpeg, _ = _require_ffmpeg()
    dest.parent.mkdir(parents=True, exist_ok=True)
    try:
        subprocess.run(
            [
                ffmpeg,
                "-y",
                "-loglevel", "error",
                "-ss", f"{at:.3f}",
                "-i", str(video_path),
                "-frames:v", "1",
                "-vf", f"scale='min({max_side},iw)':'-2'",
                str(dest),
            ],
            check=True,
            capture_output=True,
            timeout=30,
        )
    except subprocess.CalledProcessError as exc:
        raise SegmentationError(
            f"thumbnail extract failed: {exc.stderr.decode(errors='replace')[:500]}"
        ) from exc
    except subprocess.TimeoutExpired as exc:
        raise SegmentationError("thumbnail extract timed out") from exc
    if not dest.exists() or dest.stat().st_size == 0:
        raise SegmentationError("thumbnail extract produced no file")
    return dest


def iter_segments(
    video_path: Path,
    duration: float,
    window: float,
    stride: float,
    frames_per_segment: int,
):
    """Yield Segment objects covering the video."""
    for idx, (start, end) in enumerate(plan_segments(duration, window, stride)):
        frames = extract_frames(video_path, start, end, frames_per_segment)
        yield Segment(index=idx, start=start, end=end, frames=frames)
