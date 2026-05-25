from pathlib import Path

import pytest

from jemon.config import get_settings
from jemon.embedder import FakeEmbedder
from jemon.errors import SegmentationError
from jemon.pipeline import index_video
from jemon.vectors import VectorStore


def test_index_video_end_to_end(tiny_video: Path, tmp_path: Path):
    settings = get_settings()
    embedder = FakeEmbedder()
    store = VectorStore(tmp_path / "chroma", "moments")

    result = index_video(
        video_id="vid-123",
        video_path=tiny_video,
        settings=settings,
        embedder=embedder,
        vector_store=store,
        thumbnails_dir=tmp_path / "thumbs",
    )

    assert result.video_id == "vid-123"
    assert result.duration > 0
    assert result.segment_count >= 1
    assert result.failed_segments == 0
    assert result.thumbnail_path is not None
    assert result.thumbnail_path.exists()
    assert store.count() == result.segment_count


def test_index_video_is_idempotent(tiny_video: Path, tmp_path: Path):
    settings = get_settings()
    embedder = FakeEmbedder()
    store = VectorStore(tmp_path / "chroma", "moments")

    r1 = index_video(
        video_id="vid-1", video_path=tiny_video, settings=settings,
        embedder=embedder, vector_store=store, thumbnails_dir=tmp_path / "t",
    )
    r2 = index_video(
        video_id="vid-1", video_path=tiny_video, settings=settings,
        embedder=embedder, vector_store=store, thumbnails_dir=tmp_path / "t",
    )
    assert r1.segment_count == r2.segment_count
    assert store.count() == r2.segment_count


def test_index_video_corrupt_input(tmp_path: Path):
    settings = get_settings()
    embedder = FakeEmbedder()
    store = VectorStore(tmp_path / "chroma", "moments")

    bad = tmp_path / "broken.mp4"
    bad.write_bytes(b"not a video at all")

    with pytest.raises(SegmentationError):
        index_video(
            video_id="vid-bad", video_path=bad, settings=settings,
            embedder=embedder, vector_store=store, thumbnails_dir=tmp_path / "t",
        )


def test_index_video_embedder_failure_is_non_fatal(tiny_video: Path, tmp_path: Path, monkeypatch):
    """If embedding a segment raises, the rest still index."""
    from jemon.errors import EmbedderError
    settings = get_settings()
    real = FakeEmbedder()

    call_count = {"n": 0}

    class FlakyEmbedder:
        dim = real.dim

        def embed_text(self, t: str):
            return real.embed_text(t)

        def embed_frames(self, frames):
            call_count["n"] += 1
            if call_count["n"] == 1:
                raise EmbedderError("simulated failure")
            return real.embed_frames(frames)

    store = VectorStore(tmp_path / "chroma", "moments")
    result = index_video(
        video_id="vid-flaky",
        video_path=tiny_video,
        settings=settings,
        embedder=FlakyEmbedder(),
        vector_store=store,
        thumbnails_dir=tmp_path / "t",
    )
    assert result.failed_segments == 1
    assert result.segment_count >= 1
    assert store.count() == result.segment_count


def test_index_video_writes_to_both_stores_when_rerank_enabled(tiny_video: Path, tmp_path: Path):
    """With a rerank embedder + store, both primary and rerank collections fill up."""
    settings = get_settings()
    primary_emb = FakeEmbedder()
    # Use a different dim for the rerank embedder so a leaked store would crash
    # — proves the two collections are independent.
    rerank_emb = FakeEmbedder(dim=32)

    primary_store = VectorStore(tmp_path / "chroma_primary", "moments")
    rerank_store = VectorStore(tmp_path / "chroma_rerank", "moments_rerank")

    result = index_video(
        video_id="vid-dual",
        video_path=tiny_video,
        settings=settings,
        embedder=primary_emb,
        vector_store=primary_store,
        thumbnails_dir=tmp_path / "thumbs",
        rerank_embedder=rerank_emb,
        rerank_vector_store=rerank_store,
    )

    assert result.segment_count >= 1
    assert primary_store.count() == result.segment_count
    assert rerank_store.count() == result.segment_count

    # IDs are consistent across stores so the reranker can join them.
    rerank_vecs = rerank_store.get_embeddings([f"vid-dual:{i}" for i in range(result.segment_count)])
    assert rerank_vecs.shape == (result.segment_count, 32)


def test_index_video_rerank_failure_doesnt_block_primary(tiny_video: Path, tmp_path: Path):
    """If rerank embedder raises on a segment, primary still records that segment."""
    from jemon.errors import EmbedderError

    settings = get_settings()
    primary_emb = FakeEmbedder()

    class AlwaysFailRerank:
        dim = 32

        def embed_text(self, text: str):
            raise EmbedderError("text not supported")

        def embed_frames(self, frames):
            raise EmbedderError("simulated rerank failure")

    primary_store = VectorStore(tmp_path / "p", "moments")
    rerank_store = VectorStore(tmp_path / "r", "moments_rerank")

    result = index_video(
        video_id="vid-rfail",
        video_path=tiny_video,
        settings=settings,
        embedder=primary_emb,
        vector_store=primary_store,
        thumbnails_dir=tmp_path / "t",
        rerank_embedder=AlwaysFailRerank(),
        rerank_vector_store=rerank_store,
    )

    assert result.segment_count >= 1
    assert primary_store.count() == result.segment_count
    assert rerank_store.count() == 0  # nothing made it through rerank embedding


def test_search_returns_segment_from_indexed_video(tiny_video: Path, tmp_path: Path):
    """Embed video frames, then search with a vector close to a known segment's vector."""
    settings = get_settings()
    embedder = FakeEmbedder()
    store = VectorStore(tmp_path / "chroma", "moments")

    index_video(
        video_id="vid-search",
        video_path=tiny_video,
        settings=settings,
        embedder=embedder,
        vector_store=store,
        thumbnails_dir=tmp_path / "t",
    )

    # The FakeEmbedder is deterministic given identical frames; we can grab
    # the first segment's frames again to construct a known-good query.
    from jemon.segmenter import extract_frames, probe
    info = probe(tiny_video)
    frames = extract_frames(tiny_video, 0.0, min(settings.segment_seconds, info.duration), 2)
    query = embedder.embed_frames(frames)

    hits = store.search(query, top_k=3)
    assert len(hits) >= 1
    assert hits[0].video_id == "vid-search"
    assert hits[0].score > 0.5
