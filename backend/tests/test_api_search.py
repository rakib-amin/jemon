from pathlib import Path


async def test_search_empty_index_returns_empty_hits(api_client):
    r = await api_client.post("/search", json={"query": "dog catching a ball"})
    assert r.status_code == 200
    assert r.json() == {"query": "dog catching a ball", "hits": []}


async def test_search_validates_query(api_client):
    r = await api_client.post("/search", json={"query": ""})
    assert r.status_code == 422


async def test_search_validates_top_k(api_client):
    r = await api_client.post("/search", json={"query": "x", "top_k": 0})
    assert r.status_code == 422
    r = await api_client.post("/search", json={"query": "x", "top_k": 1000})
    assert r.status_code == 422


async def test_search_with_rerank_enabled_end_to_end(monkeypatch, tiny_video: Path):
    """With JEMON_RERANK_BACKEND=fake, the search path should still return hits
    (proving the dual-store pipeline and overfetch+rerank wiring works)."""
    monkeypatch.setenv("JEMON_RERANK_BACKEND", "fake")
    monkeypatch.setenv("JEMON_RERANK_OVERFETCH", "3")
    monkeypatch.setenv("JEMON_RERANK_FRAMES_PER_SEGMENT", "2")

    from jemon import config, services
    config._settings = None
    services.clear_context_for_tests()
    services.reset_job_queue_for_tests()

    from jemon import db as db_mod
    db_mod._engine = None
    db_mod._sessionmaker = None

    import httpx
    from jemon.db import init_db
    from jemon.main import create_app

    await init_db()
    app = create_app()
    transport = httpx.ASGITransport(app=app)
    async with httpx.AsyncClient(transport=transport, base_url="http://testserver") as client:
        async with app.router.lifespan_context(app):
            with tiny_video.open("rb") as f:
                body = f.read()
            r = await client.post("/videos", files={"file": ("a.mp4", body, "video/mp4")})
            assert r.status_code in (200, 202)

            from jemon.services import get_job_queue
            await get_job_queue().wait_idle(timeout=60)

            r = await client.post("/search", json={"query": "anything", "top_k": 2})
            assert r.status_code == 200
            hits = r.json()["hits"]
            assert hits  # rerank path returned something

            # Both stores should have content.
            ctx = services.get_context()
            assert ctx.reranker is not None
            assert ctx.rerank_vector_store is not None
            assert ctx.rerank_vector_store.count() > 0


async def test_search_by_clip_returns_both_lists(api_client, tiny_video: Path):
    """End-to-end: upload, wait for indexing, run /search/by-clip,
    expect both clip_hits and (absent rerank) empty vjepa_hits."""
    with tiny_video.open("rb") as f:
        body = f.read()
    r = await api_client.post("/videos", files={"file": ("a.mp4", body, "video/mp4")})
    assert r.status_code in (200, 202)
    vid = r.json()["video_id"]

    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    r = await api_client.post(
        "/search/by-clip",
        json={"video_id": vid, "start": 0.0, "end": 1.0, "top_k": 5},
    )
    assert r.status_code == 200
    body = r.json()
    assert body["query_video_id"] == vid
    assert body["query_start"] == 0.0
    assert body["vjepa_available"] is False  # rerank backend = none by default in tests
    assert isinstance(body["clip_hits"], list)
    assert isinstance(body["vjepa_hits"], list)
    assert body["vjepa_hits"] == []
    # The query segment itself (vid, ~0-1s) should be filtered out.
    for hit in body["clip_hits"]:
        assert not (hit["video_id"] == vid and hit["start"] < 1.0 and hit["end"] > 0.0)


async def test_search_by_clip_rejects_invalid_range(api_client, tiny_video: Path):
    with tiny_video.open("rb") as f:
        body = f.read()
    r = await api_client.post("/videos", files={"file": ("a.mp4", body, "video/mp4")})
    vid = r.json()["video_id"]

    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    # end <= start
    r = await api_client.post(
        "/search/by-clip", json={"query_video_id": vid, "video_id": vid, "start": 1.0, "end": 1.0, "top_k": 5},
    )
    assert r.status_code in (422,)


async def test_search_by_clip_unknown_video_404(api_client):
    r = await api_client.post(
        "/search/by-clip",
        json={"video_id": "no-such-id", "start": 0.0, "end": 1.0, "top_k": 5},
    )
    assert r.status_code == 404


async def test_judgement_endpoint_appends_to_jsonl(api_client, tmp_path):
    """POST /search/judgement appends a row to data/judgements.jsonl."""
    payload = {
        "query_video_id": "test-vid",
        "query_start": 0.0,
        "query_end": 4.0,
        "winner": "clip",
        "shown_clip_hits": ["a:0", "b:3"],
        "shown_vjepa_hits": [],
        "note": "CLIP nailed it",
    }
    r1 = await api_client.post("/search/judgement", json=payload)
    assert r1.status_code == 200
    assert r1.json()["recorded"] is True
    assert r1.json()["judgement_count"] == 1

    # Second post increments the counter and appends a new line.
    r2 = await api_client.post("/search/judgement", json={**payload, "winner": "vjepa"})
    assert r2.status_code == 200
    assert r2.json()["judgement_count"] == 2

    # File on disk should have two valid JSON lines.
    from jemon.services import get_context
    path = get_context().settings.data_dir / "judgements.jsonl"
    assert path.exists()
    lines = path.read_text().splitlines()
    assert len(lines) == 2
    import json
    parsed = [json.loads(line) for line in lines]
    assert parsed[0]["winner"] == "clip"
    assert parsed[1]["winner"] == "vjepa"
    assert "ts" in parsed[0] and "embedder_backend" in parsed[0]


async def test_judgement_rejects_invalid_winner(api_client):
    r = await api_client.post(
        "/search/judgement",
        json={
            "query_video_id": "x", "query_start": 0, "query_end": 1,
            "winner": "garbage", "shown_clip_hits": [], "shown_vjepa_hits": [],
        },
    )
    assert r.status_code == 422


async def test_search_filtered_by_video_id(api_client, tiny_video: Path):
    with tiny_video.open("rb") as f:
        body = f.read()
    r1 = await api_client.post(
        "/videos", files={"file": ("a.mp4", body, "video/mp4")}
    )
    r2 = await api_client.post(
        "/videos", files={"file": ("b.mp4", body, "video/mp4")}
    )
    vid1 = r1.json()["video_id"]
    vid2 = r2.json()["video_id"]

    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    r = await api_client.post("/search", json={"query": "x", "top_k": 10, "video_id": vid1})
    assert r.status_code == 200
    hits = r.json()["hits"]
    assert hits
    assert all(h["video_id"] == vid1 for h in hits)
    assert not any(h["video_id"] == vid2 for h in hits)
