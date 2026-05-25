from pathlib import Path

import numpy as np
import pytest

from jemon.vectors import VectorStore


def _vec(seed: int, dim: int = 64) -> np.ndarray:
    rng = np.random.default_rng(seed)
    v = rng.standard_normal(dim).astype(np.float32)
    return v / float(np.linalg.norm(v))


def test_upsert_and_count(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    assert store.count() == 0
    store.upsert_segments(
        video_id="vid1",
        segment_indices=[0, 1, 2],
        embeddings=[_vec(1), _vec(2), _vec(3)],
        starts=[0.0, 2.0, 4.0],
        ends=[2.0, 4.0, 6.0],
    )
    assert store.count() == 3


def test_upsert_is_idempotent(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    args = dict(
        video_id="vid1",
        segment_indices=[0, 1],
        embeddings=[_vec(1), _vec(2)],
        starts=[0.0, 2.0],
        ends=[2.0, 4.0],
    )
    store.upsert_segments(**args)
    store.upsert_segments(**args)
    assert store.count() == 2


def test_search_returns_nearest_first(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    target = _vec(42)
    far = _vec(9999)
    store.upsert_segments(
        video_id="vid1",
        segment_indices=[0, 1],
        embeddings=[far, target],
        starts=[0.0, 5.0],
        ends=[2.0, 7.0],
    )
    hits = store.search(target, top_k=2)
    assert len(hits) == 2
    assert hits[0].segment_index == 1
    assert hits[0].score >= hits[1].score
    assert hits[0].start == 5.0


def test_search_score_in_range(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    v = _vec(7)
    store.upsert_segments(
        video_id="vid", segment_indices=[0], embeddings=[v], starts=[0.0], ends=[1.0]
    )
    hits = store.search(v, top_k=1)
    assert len(hits) == 1
    assert 0.0 <= hits[0].score <= 1.0
    # Identical vector should score very close to 1.0.
    assert hits[0].score > 0.99


def test_filter_by_video_id(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    store.upsert_segments(
        video_id="A", segment_indices=[0], embeddings=[_vec(1)], starts=[0.0], ends=[1.0]
    )
    store.upsert_segments(
        video_id="B", segment_indices=[0], embeddings=[_vec(2)], starts=[0.0], ends=[1.0]
    )
    hits = store.search(_vec(1), top_k=10, video_id="A")
    assert len(hits) == 1
    assert hits[0].video_id == "A"


def test_delete_video(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    store.upsert_segments(
        video_id="A", segment_indices=[0, 1],
        embeddings=[_vec(1), _vec(2)], starts=[0.0, 1.0], ends=[1.0, 2.0],
    )
    store.upsert_segments(
        video_id="B", segment_indices=[0],
        embeddings=[_vec(3)], starts=[0.0], ends=[1.0],
    )
    assert store.count() == 3
    store.delete_video("A")
    assert store.count() == 1
    hits = store.search(_vec(3), top_k=5)
    assert all(h.video_id == "B" for h in hits)


def test_empty_upsert_is_noop(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    store.upsert_segments(
        video_id="A", segment_indices=[], embeddings=[], starts=[], ends=[]
    )
    assert store.count() == 0


def test_list_segments_returns_in_index_order(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    store.upsert_segments(
        video_id="A",
        segment_indices=[2, 0, 1],   # intentionally unordered
        embeddings=[_vec(1), _vec(2), _vec(3)],
        starts=[4.0, 0.0, 2.0],
        ends=[6.0, 2.0, 4.0],
    )
    store.upsert_segments(
        video_id="B",
        segment_indices=[0],
        embeddings=[_vec(4)],
        starts=[0.0],
        ends=[1.0],
    )

    out = store.list_segments("A")
    assert [s.segment_index for s in out] == [0, 1, 2]
    assert all(s.video_id == "A" for s in out)
    assert all(s.score == 1.0 for s in out)


def test_list_segments_empty_for_unknown_video(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    assert store.list_segments("nope") == []


def test_get_embeddings_preserves_input_order(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    v0, v1, v2 = _vec(10), _vec(20), _vec(30)
    store.upsert_segments(
        video_id="A",
        segment_indices=[0, 1, 2],
        embeddings=[v0, v1, v2],
        starts=[0.0, 1.0, 2.0],
        ends=[1.0, 2.0, 3.0],
    )

    # Request in reverse order; result rows should match.
    out = store.get_embeddings(["A:2", "A:0", "A:1"])
    assert out.shape == (3, 64)
    assert np.allclose(out[0], v2)
    assert np.allclose(out[1], v0)
    assert np.allclose(out[2], v1)


def test_get_embeddings_missing_ids_become_zero_rows(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    v0 = _vec(7)
    store.upsert_segments(
        video_id="A", segment_indices=[0], embeddings=[v0], starts=[0.0], ends=[1.0]
    )

    out = store.get_embeddings(["A:0", "A:missing"])
    assert out.shape == (2, 64)
    assert np.allclose(out[0], v0)
    assert float(np.linalg.norm(out[1])) == 0.0


def test_get_embeddings_empty_input(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    out = store.get_embeddings([])
    assert out.shape == (0, 0)


def test_upsert_validates_lengths(tmp_path: Path):
    store = VectorStore(tmp_path / "chroma", "test")
    with pytest.raises(ValueError):
        store.upsert_segments(
            video_id="A",
            segment_indices=[0, 1],
            embeddings=[_vec(1)],  # length mismatch
            starts=[0.0, 1.0],
            ends=[1.0, 2.0],
        )
