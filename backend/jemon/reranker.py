"""Cohesion rerank for hybrid retrieval.

The primary retriever (CLIP) handles text-to-video search by producing a
candidate set. A reranker re-orders that candidate set using a secondary
embedding model (V-JEPA) that does NOT share a space with the query
encoder. Because V-JEPA has no text encoder, we score candidates by their
visual cohesion to each other instead of to the query.

CohesionReranker rewards segments inside a tight V-JEPA cluster — the
intuition is that if CLIP confidently returned several candidates and most
of them look visually/temporally similar (per V-JEPA), the cluster centre
is more likely to be a true positive than a lone outlier the primary
retriever picked by chance.

Both score components (primary, cohesion) are min-max normalised within
the candidate set before blending, so `alpha` is a meaningful equal-weight
knob at 0.5 even when CLIP scores live in a narrow band.
"""

from __future__ import annotations

import logging
from abc import ABC, abstractmethod

import numpy as np

from .vectors import SearchHit, VectorStore

log = logging.getLogger(__name__)


class Reranker(ABC):
    @abstractmethod
    def rerank(
        self,
        hits: list[SearchHit],
        *,
        top_k: int,
        alpha: float,
    ) -> list[SearchHit]:
        """Return the top `top_k` hits after blending primary + secondary scores."""


def _normalize_unit(x: np.ndarray) -> np.ndarray:
    """Min-max normalize to [0, 1]. Constant arrays collapse to 0.5."""
    lo = float(x.min())
    hi = float(x.max())
    if hi - lo < 1e-9:
        return np.full_like(x, 0.5, dtype=np.float32)
    return ((x - lo) / (hi - lo)).astype(np.float32)


class CohesionReranker(Reranker):
    """Re-order candidates by mean cosine similarity to the other candidates.

    Looks up each hit's secondary embedding in `vector_store` (keyed by
    `video_id:segment_index`). Hits whose secondary vector is missing fall
    to the end of the result list in their primary order — this happens
    when rerank was enabled after some videos were already indexed.
    """

    def __init__(self, vector_store: VectorStore) -> None:
        self._store = vector_store

    def rerank(
        self,
        hits: list[SearchHit],
        *,
        top_k: int,
        alpha: float,
    ) -> list[SearchHit]:
        if len(hits) == 0:
            return []
        if len(hits) == 1:
            return hits[:top_k]

        ids = [f"{h.video_id}:{h.segment_index}" for h in hits]
        matrix = self._store.get_embeddings(ids)

        if matrix.size == 0:
            log.warning("rerank: no secondary vectors at all; returning primary order")
            return hits[:top_k]

        norms = np.linalg.norm(matrix, axis=1)
        have = [i for i, n in enumerate(norms) if n > 1e-6]
        missing = [i for i in range(len(hits)) if i not in set(have)]

        if not have:
            log.warning(
                "rerank: no secondary vectors found for any of %d candidates; "
                "returning primary order", len(hits),
            )
            return hits[:top_k]

        sub = matrix[have]
        sub = sub / np.linalg.norm(sub, axis=1, keepdims=True)
        sim = sub @ sub.T
        np.fill_diagonal(sim, 0.0)
        m = sim.shape[0]
        cohesion = sim.sum(axis=1) / max(m - 1, 1)

        primary = np.array([hits[i].score for i in have], dtype=np.float32)
        primary_n = _normalize_unit(primary)
        cohesion_n = _normalize_unit(cohesion)
        blended = alpha * primary_n + (1.0 - alpha) * cohesion_n

        order = np.argsort(-blended)
        out: list[SearchHit] = []
        for j in order:
            if len(out) >= top_k:
                break
            i = have[int(j)]
            h = hits[i]
            out.append(
                SearchHit(
                    video_id=h.video_id,
                    segment_index=h.segment_index,
                    start=h.start,
                    end=h.end,
                    score=float(blended[int(j)]),
                )
            )

        for i in missing:
            if len(out) >= top_k:
                break
            out.append(hits[i])

        return out


def build_reranker(backend: str, vector_store: VectorStore | None) -> Reranker | None:
    backend = (backend or "none").lower()
    if backend == "none":
        return None
    if backend in ("vjepa", "fake"):
        if vector_store is None:
            raise ValueError(f"Reranker backend {backend!r} requires a vector_store")
        return CohesionReranker(vector_store)
    raise ValueError(f"Unknown reranker backend: {backend!r}")
