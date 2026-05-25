from pathlib import Path

import numpy as np

from jemon.reranker import CohesionReranker, build_reranker
from jemon.vectors import SearchHit, VectorStore


def _seed_store(store: VectorStore, vectors: dict[tuple[str, int], np.ndarray]) -> None:
    """Upsert a dict of (video_id, segment_index) -> vector into the store."""
    by_vid: dict[str, list[tuple[int, np.ndarray]]] = {}
    for (vid, idx), vec in vectors.items():
        by_vid.setdefault(vid, []).append((idx, vec))
    for vid, rows in by_vid.items():
        rows.sort()
        indices = [r[0] for r in rows]
        embs = [r[1] for r in rows]
        store.upsert_segments(
            video_id=vid,
            segment_indices=indices,
            embeddings=embs,
            starts=[float(i) for i in indices],
            ends=[float(i) + 1.0 for i in indices],
        )


def _hit(video_id: str, idx: int, score: float) -> SearchHit:
    return SearchHit(
        video_id=video_id,
        segment_index=idx,
        start=float(idx),
        end=float(idx) + 1.0,
        score=score,
    )


def _unit(seed: int, dim: int = 8) -> np.ndarray:
    rng = np.random.default_rng(seed)
    v = rng.standard_normal(dim).astype(np.float32)
    return v / float(np.linalg.norm(v))


def test_cohesion_promotes_tight_cluster(tmp_path: Path) -> None:
    store = VectorStore(tmp_path / "rerank", "rerank")

    # Build 4 visually similar vectors + 1 outlier. All start with the SAME
    # primary score so the rerank component is the only thing reordering.
    base = _unit(1)
    cluster_vecs = [base + 0.02 * _unit(100 + i) for i in range(4)]
    cluster_vecs = [v / float(np.linalg.norm(v)) for v in cluster_vecs]
    outlier = _unit(9999)

    vectors = {
        ("vid", 0): cluster_vecs[0],
        ("vid", 1): cluster_vecs[1],
        ("vid", 2): cluster_vecs[2],
        ("vid", 3): cluster_vecs[3],
        ("vid", 4): outlier,
    }
    _seed_store(store, vectors)

    hits = [
        _hit("vid", 0, 0.5),
        _hit("vid", 1, 0.5),
        _hit("vid", 2, 0.5),
        _hit("vid", 3, 0.5),
        _hit("vid", 4, 0.5),
    ]
    reranker = CohesionReranker(store)
    out = reranker.rerank(hits, top_k=5, alpha=0.0)  # pure cohesion

    # Outlier (index 4) should be last after cohesion rerank.
    assert out[-1].segment_index == 4
    cluster_indices = {h.segment_index for h in out[:4]}
    assert cluster_indices == {0, 1, 2, 3}


def test_cohesion_alpha_one_preserves_primary_order(tmp_path: Path) -> None:
    store = VectorStore(tmp_path / "rerank", "rerank")
    _seed_store(store, {("vid", i): _unit(i + 1) for i in range(5)})

    # Primary score strictly decreasing — alpha=1.0 should keep this order.
    hits = [_hit("vid", i, 1.0 - 0.1 * i) for i in range(5)]
    out = CohesionReranker(store).rerank(hits, top_k=5, alpha=1.0)

    assert [h.segment_index for h in out] == [0, 1, 2, 3, 4]


def test_cohesion_falls_back_when_no_rerank_vectors(tmp_path: Path) -> None:
    """Hits with no secondary vector stay in primary order at the bottom."""
    store = VectorStore(tmp_path / "rerank", "rerank")
    # Deliberately empty store.

    hits = [
        _hit("vid", 0, 0.9),
        _hit("vid", 1, 0.8),
        _hit("vid", 2, 0.7),
    ]
    out = CohesionReranker(store).rerank(hits, top_k=3, alpha=0.5)

    # Order preserved because nothing could be reranked.
    assert [h.segment_index for h in out] == [0, 1, 2]


def test_cohesion_missing_some_vectors(tmp_path: Path) -> None:
    """Hits with rerank vectors get reranked; the rest get appended in primary order."""
    store = VectorStore(tmp_path / "rerank", "rerank")
    # Only segments 0 and 1 have rerank vectors.
    base = _unit(1)
    _seed_store(
        store,
        {
            ("vid", 0): base,
            ("vid", 1): base + 0.001 * _unit(2),
        },
    )

    hits = [
        _hit("vid", 0, 0.4),
        _hit("vid", 1, 0.4),
        _hit("vid", 2, 0.4),  # no rerank vector
        _hit("vid", 3, 0.4),  # no rerank vector
    ]
    out = CohesionReranker(store).rerank(hits, top_k=4, alpha=0.0)
    ids = [h.segment_index for h in out]

    # 0 and 1 (rerankable) come first; 2 and 3 fill the tail in primary order.
    assert set(ids[:2]) == {0, 1}
    assert ids[2:] == [2, 3]


def test_cohesion_passthrough_for_single_hit(tmp_path: Path) -> None:
    store = VectorStore(tmp_path / "rerank", "rerank")
    _seed_store(store, {("vid", 0): _unit(1)})
    hits = [_hit("vid", 0, 0.42)]
    out = CohesionReranker(store).rerank(hits, top_k=5, alpha=0.5)
    assert out == hits


def test_cohesion_respects_top_k(tmp_path: Path) -> None:
    store = VectorStore(tmp_path / "rerank", "rerank")
    _seed_store(store, {("vid", i): _unit(i + 1) for i in range(10)})
    hits = [_hit("vid", i, 0.9 - 0.05 * i) for i in range(10)]
    out = CohesionReranker(store).rerank(hits, top_k=3, alpha=1.0)
    assert len(out) == 3


def test_build_reranker_none_returns_none(tmp_path: Path) -> None:
    assert build_reranker("none", None) is None


def test_build_reranker_vjepa_returns_cohesion(tmp_path: Path) -> None:
    store = VectorStore(tmp_path / "rerank", "rerank")
    r = build_reranker("vjepa", store)
    assert isinstance(r, CohesionReranker)


def test_build_reranker_unknown_raises() -> None:
    import pytest

    with pytest.raises(ValueError):
        build_reranker("not-a-backend", None)
