"""Vector storage on top of ChromaDB (persistent client).

We treat each (video_id, segment_index) as a unique vector id. Metadata is
stored alongside so search can return playable timestamps without a DB hit.
"""

from __future__ import annotations

from collections.abc import Sequence
from dataclasses import dataclass
from pathlib import Path

import numpy as np


@dataclass(frozen=True)
class SearchHit:
    video_id: str
    segment_index: int
    start: float
    end: float
    score: float  # 1.0 = identical, lower is more distant


class VectorStore:
    """Thin wrapper over a Chroma persistent collection."""

    def __init__(self, persist_dir: Path, collection_name: str = "moments") -> None:
        import chromadb
        from chromadb.config import Settings as ChromaSettings

        persist_dir.mkdir(parents=True, exist_ok=True)
        self._client = chromadb.PersistentClient(
            path=str(persist_dir),
            settings=ChromaSettings(anonymized_telemetry=False, allow_reset=True),
        )
        self._collection = self._client.get_or_create_collection(
            name=collection_name,
            metadata={"hnsw:space": "cosine"},
        )

    @staticmethod
    def _id(video_id: str, segment_index: int) -> str:
        return f"{video_id}:{segment_index}"

    def upsert_segments(
        self,
        video_id: str,
        segment_indices: Sequence[int],
        embeddings: Sequence[np.ndarray],
        starts: Sequence[float],
        ends: Sequence[float],
    ) -> None:
        if not segment_indices:
            return
        n = len(segment_indices)
        if not (len(embeddings) == n and len(starts) == n and len(ends) == n):
            raise ValueError("upsert_segments: input lists must have equal length")
        ids = [self._id(video_id, i) for i in segment_indices]
        metadatas = [
            {
                "video_id": video_id,
                "segment_index": int(idx),
                "start": float(s),
                "end": float(e),
            }
            for idx, s, e in zip(segment_indices, starts, ends, strict=True)
        ]
        vectors = [emb.astype(np.float32).tolist() for emb in embeddings]
        self._collection.upsert(ids=ids, embeddings=vectors, metadatas=metadatas)

    def delete_video(self, video_id: str) -> None:
        self._collection.delete(where={"video_id": video_id})

    def count(self) -> int:
        return int(self._collection.count())

    def search(
        self,
        query_embedding: np.ndarray,
        top_k: int = 10,
        video_id: str | None = None,
    ) -> list[SearchHit]:
        where = {"video_id": video_id} if video_id else None
        res = self._collection.query(
            query_embeddings=[query_embedding.astype(np.float32).tolist()],
            n_results=top_k,
            where=where,
        )
        # Chroma returns lists-of-lists (per query). We have one query.
        metadatas = (res.get("metadatas") or [[]])[0]
        distances = (res.get("distances") or [[]])[0]

        hits: list[SearchHit] = []
        for meta, dist in zip(metadatas, distances, strict=False):
            if not meta:
                continue
            # cosine distance in Chroma is 1 - cosine_similarity. Convert back.
            score = max(0.0, 1.0 - float(dist))
            hits.append(
                SearchHit(
                    video_id=str(meta["video_id"]),
                    segment_index=int(meta["segment_index"]),
                    start=float(meta["start"]),
                    end=float(meta["end"]),
                    score=score,
                )
            )
        return hits

    def get_embeddings(self, ids: Sequence[str]) -> np.ndarray:
        """Fetch stored vectors for the given ids, preserving input order.

        Returns shape (len(ids), dim). Missing ids become zero rows so the
        caller can detect them via L2 norm. Returns shape (0, 0) when `ids`
        is empty.
        """
        if not ids:
            return np.zeros((0, 0), dtype=np.float32)
        res = self._collection.get(ids=list(ids), include=["embeddings"])
        # Chroma returns embeddings as a numpy array; cannot use `or []`
        # because numpy refuses truthiness on multi-element arrays.
        got_ids = res.get("ids")
        got_embs = res.get("embeddings")
        if got_ids is None or got_embs is None or len(got_ids) == 0:
            return np.zeros((len(ids), 0), dtype=np.float32)
        by_id: dict[str, np.ndarray] = {
            gid: np.asarray(emb, dtype=np.float32) for gid, emb in zip(got_ids, got_embs)
        }
        dim = next(iter(by_id.values())).shape[0]
        out = np.zeros((len(ids), dim), dtype=np.float32)
        for i, qid in enumerate(ids):
            if qid in by_id:
                out[i] = by_id[qid]
        return out

    def reset(self) -> None:
        """Drop everything in the collection. Test-only."""
        name = self._collection.name
        self._client.delete_collection(name)
        self._collection = self._client.get_or_create_collection(
            name=name, metadata={"hnsw:space": "cosine"}
        )

    def list_segments(self, video_id: str) -> list[SearchHit]:
        """Return all segments for a video, ordered by segment_index.

        Score is 1.0 for every row — this isn't a search, just a listing.
        """
        res = self._collection.get(
            where={"video_id": video_id},
            include=["metadatas"],
        )
        metadatas = res.get("metadatas") or []
        hits: list[SearchHit] = []
        for meta in metadatas:
            if not meta:
                continue
            hits.append(
                SearchHit(
                    video_id=str(meta["video_id"]),
                    segment_index=int(meta["segment_index"]),
                    start=float(meta["start"]),
                    end=float(meta["end"]),
                    score=1.0,
                )
            )
        hits.sort(key=lambda h: h.segment_index)
        return hits
