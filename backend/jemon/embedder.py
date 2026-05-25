"""Embedding backends.

`ClipEmbedder` wraps a HuggingFace CLIP checkpoint and produces text and
image embeddings in a shared space. `FakeEmbedder` is deterministic and
CPU-only — used by the test suite and any environment where downloading a
model is undesirable. `VJepaEmbedder` wraps Meta V-JEPA 2 for visual-only
embeddings — `embed_text` raises because V-JEPA has no text encoder.

V-JEPA is intended for the cohesion-rerank path (see `jemon.reranker`),
not as a standalone retrieval backend.
"""

from __future__ import annotations

import hashlib
from abc import ABC, abstractmethod
from collections.abc import Sequence

import numpy as np
from PIL import Image

from .errors import EmbedderError


class Embedder(ABC):
    """Bi-modal embedder. Produces L2-normalized vectors in a shared space."""

    dim: int

    @abstractmethod
    def embed_text(self, text: str) -> np.ndarray:
        """Return a (dim,) float32 vector for `text`."""

    @abstractmethod
    def embed_frames(self, frames: Sequence[Image.Image]) -> np.ndarray:
        """Return a (dim,) float32 vector representing the aggregated frames."""


def _l2_normalize(v: np.ndarray) -> np.ndarray:
    n = float(np.linalg.norm(v))
    if n < 1e-12:
        # Avoid divide-by-zero; return a stable unit vector instead.
        out = np.zeros_like(v, dtype=np.float32)
        out[0] = 1.0
        return out
    return (v / n).astype(np.float32)


class FakeEmbedder(Embedder):
    """Deterministic stand-in for unit tests and offline CI.

    Produces unit vectors derived from a SHA-256 hash, so identical inputs
    yield identical embeddings and similar inputs cluster only by collision.
    Text and frame spaces are intentionally distinct — tests that need
    cross-modal "matches" can use `seed_for_text` to align them.
    """

    def __init__(self, dim: int = 64) -> None:
        if dim < 8:
            raise EmbedderError("FakeEmbedder dim must be >= 8")
        self.dim = dim

    def _from_bytes(self, b: bytes) -> np.ndarray:
        h = hashlib.sha256(b).digest()
        # Tile the 32-byte digest up to dim*4 bytes, then read as int32 → float.
        needed = self.dim * 4
        tiled = (h * ((needed // len(h)) + 1))[:needed]
        ints = np.frombuffer(tiled, dtype=np.int32).astype(np.float32)
        ints = ints / np.float32(2**31)
        return _l2_normalize(ints)

    def embed_text(self, text: str) -> np.ndarray:
        return self._from_bytes(b"TEXT:" + text.strip().lower().encode("utf-8"))

    def embed_frames(self, frames: Sequence[Image.Image]) -> np.ndarray:
        if not frames:
            raise EmbedderError("Cannot embed zero frames")
        # Build a stable digest from each frame's downsampled bytes.
        h = hashlib.sha256()
        h.update(b"FRAMES:")
        for f in frames:
            small = f.convert("RGB").resize((16, 16))
            h.update(small.tobytes())
        return self._from_bytes(h.digest())


class ClipEmbedder(Embedder):
    """HuggingFace CLIP. Loads lazily to keep import-time fast."""

    def __init__(self, model_name: str = "openai/clip-vit-base-patch32") -> None:
        self.model_name = model_name
        self._model = None
        self._processor = None
        self._device = "cpu"
        self.dim = 512  # ViT-B/32 projection dim; overwritten on first load.

    def _load(self) -> None:
        if self._model is not None:
            return
        try:
            import torch
            from transformers import CLIPModel, CLIPProcessor
        except ImportError as exc:
            raise EmbedderError(
                "torch and transformers are required for ClipEmbedder. "
                "Install with `pip install jemon[clip]`."
            ) from exc

        try:
            self._model = CLIPModel.from_pretrained(self.model_name)
            self._processor = CLIPProcessor.from_pretrained(self.model_name)
        except Exception as exc:
            raise EmbedderError(f"Failed to load CLIP model {self.model_name!r}: {exc}") from exc

        self._device = "cuda" if torch.cuda.is_available() else "cpu"
        self._model.to(self._device).eval()
        self.dim = int(self._model.config.projection_dim)

    def embed_text(self, text: str) -> np.ndarray:
        self._load()
        import torch

        assert self._model is not None and self._processor is not None
        try:
            inputs = self._processor(text=[text], return_tensors="pt", padding=True, truncation=True)
            inputs = {k: v.to(self._device) for k, v in inputs.items()}
            with torch.no_grad():
                feats = self._model.get_text_features(**inputs)
            vec = feats[0].detach().cpu().numpy().astype(np.float32)
        except Exception as exc:
            raise EmbedderError(f"CLIP text encoding failed: {exc}") from exc
        return _l2_normalize(vec)

    def embed_frames(self, frames: Sequence[Image.Image]) -> np.ndarray:
        self._load()
        import torch

        if not frames:
            raise EmbedderError("Cannot embed zero frames")
        assert self._model is not None and self._processor is not None
        try:
            inputs = self._processor(images=list(frames), return_tensors="pt")
            inputs = {k: v.to(self._device) for k, v in inputs.items()}
            with torch.no_grad():
                feats = self._model.get_image_features(**inputs)
            # Average pool across frames, then renormalize.
            mean = feats.mean(dim=0).detach().cpu().numpy().astype(np.float32)
        except Exception as exc:
            raise EmbedderError(f"CLIP image encoding failed: {exc}") from exc
        return _l2_normalize(mean)


class VJepaEmbedder(Embedder):
    """Meta V-JEPA 2 video encoder. Visual-only — `embed_text` raises.

    Designed for rerank, not text-to-video retrieval. V-JEPA 2 produces a
    sequence of patch embeddings per clip; we mean-pool to a single
    `hidden_size`-d vector and L2-normalize.
    """

    def __init__(self, model_name: str = "facebook/vjepa2-vitl-fpc16-256") -> None:
        self.model_name = model_name
        self._model = None
        self._processor = None
        self._device = "cpu"
        self.dim = 1024  # ViT-L hidden size; overwritten on load.

    def _load(self) -> None:
        if self._model is not None:
            return
        try:
            import torch
            from transformers import AutoModel, AutoVideoProcessor
        except ImportError as exc:
            raise EmbedderError(
                "torch and transformers are required for VJepaEmbedder. "
                "Install with `pip install jemon[vjepa]`."
            ) from exc

        try:
            self._processor = AutoVideoProcessor.from_pretrained(self.model_name)
            self._model = AutoModel.from_pretrained(self.model_name)
        except Exception as exc:
            raise EmbedderError(
                f"Failed to load V-JEPA model {self.model_name!r}. "
                f"If the auto class is missing, upgrade transformers (>=4.46). "
                f"Underlying error: {exc}"
            ) from exc

        self._device = "cuda" if torch.cuda.is_available() else "cpu"
        self._model.to(self._device).eval()
        cfg = self._model.config
        self.dim = int(getattr(cfg, "hidden_size", self.dim))

    def embed_text(self, text: str) -> np.ndarray:
        raise EmbedderError(
            "V-JEPA has no text encoder; use it as a reranker behind CLIP, "
            "not for direct text queries."
        )

    def embed_frames(self, frames: Sequence[Image.Image]) -> np.ndarray:
        self._load()
        import torch

        if not frames:
            raise EmbedderError("Cannot embed zero frames")
        assert self._model is not None and self._processor is not None
        try:
            video = [np.asarray(f.convert("RGB")) for f in frames]
            inputs = self._processor(videos=[video], return_tensors="pt")
            inputs = {k: v.to(self._device) for k, v in inputs.items()}
            with torch.no_grad():
                outputs = self._model(**inputs)
            # last_hidden_state: (B, seq_len, D). Mean-pool over sequence.
            feats = outputs.last_hidden_state.mean(dim=1)
            vec = feats[0].detach().cpu().numpy().astype(np.float32)
        except Exception as exc:
            raise EmbedderError(f"V-JEPA encoding failed: {exc}") from exc
        return _l2_normalize(vec)


def build_embedder(backend: str, model_name: str = "") -> Embedder:
    backend = backend.lower()
    if backend == "fake":
        return FakeEmbedder()
    if backend == "clip":
        return ClipEmbedder(model_name=model_name or "openai/clip-vit-base-patch32")
    if backend == "vjepa":
        return VJepaEmbedder(model_name=model_name or "facebook/vjepa2-vitl-fpc16-256")
    raise EmbedderError(f"Unknown embedder backend: {backend!r}")
