from pathlib import Path


async def test_health(api_client):
    r = await api_client.get("/health")
    assert r.status_code == 200
    body = r.json()
    assert body["status"] == "ok"
    assert body["embedder"] == "fake"


async def test_root(api_client):
    r = await api_client.get("/")
    assert r.status_code == 200
    assert r.json()["name"] == "jemon"


async def test_upload_rejects_unsupported_mime(api_client):
    r = await api_client.post(
        "/videos",
        files={"file": ("note.txt", b"hello", "text/plain")},
    )
    assert r.status_code == 415


async def test_upload_rejects_empty_file(api_client):
    r = await api_client.post(
        "/videos",
        files={"file": ("v.mp4", b"", "video/mp4")},
    )
    assert r.status_code == 400


async def test_upload_rejects_oversize(api_client, monkeypatch, tmp_path: Path):
    from jemon import config
    config._settings.max_upload_mb = 0  # any non-zero upload fails

    payload = b"x" * 2048
    r = await api_client.post(
        "/videos",
        files={"file": ("v.mp4", payload, "video/mp4")},
    )
    assert r.status_code == 413


async def test_full_upload_index_search_flow(api_client, tiny_video: Path):
    """End-to-end: upload → wait for indexing → search → result points to the video."""
    with tiny_video.open("rb") as f:
        r = await api_client.post(
            "/videos",
            files={"file": (tiny_video.name, f.read(), "video/mp4")},
        )
    assert r.status_code == 202, r.text
    upload = r.json()
    video_id = upload["video_id"]
    assert upload["status"] == "pending"

    # Wait for the in-process worker to drain.
    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    job = (await api_client.get(f"/jobs/{video_id}")).json()
    assert job["status"] == "ready", job
    assert job["segment_count"] >= 1

    # List should contain our video.
    listed = (await api_client.get("/videos")).json()
    assert any(v["id"] == video_id for v in listed)

    # Detail endpoint.
    detail = (await api_client.get(f"/videos/{video_id}")).json()
    assert detail["status"] == "ready"
    assert detail["thumbnail_url"]
    assert detail["stream_url"].endswith(f"/videos/{video_id}/stream")

    # Search returns something pointing to our video.
    r = await api_client.post("/search", json={"query": "anything", "top_k": 5})
    assert r.status_code == 200
    hits = r.json()["hits"]
    assert len(hits) >= 1
    assert any(h["video_id"] == video_id for h in hits)


async def test_video_detail_404(api_client):
    r = await api_client.get("/videos/nonexistent-id")
    assert r.status_code == 404


async def test_job_404(api_client):
    r = await api_client.get("/jobs/nonexistent-id")
    assert r.status_code == 404


async def test_delete_video(api_client, tiny_video: Path):
    with tiny_video.open("rb") as f:
        r = await api_client.post(
            "/videos",
            files={"file": (tiny_video.name, f.read(), "video/mp4")},
        )
    video_id = r.json()["video_id"]
    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    r = await api_client.delete(f"/videos/{video_id}")
    assert r.status_code == 204

    r = await api_client.get(f"/videos/{video_id}")
    assert r.status_code == 404


async def test_stream_video_range(api_client, tiny_video: Path):
    with tiny_video.open("rb") as f:
        body = f.read()
    r = await api_client.post(
        "/videos",
        files={"file": ("t.mp4", body, "video/mp4")},
    )
    video_id = r.json()["video_id"]
    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    # Full range
    r = await api_client.get(f"/videos/{video_id}/stream")
    assert r.status_code == 200
    assert r.headers["accept-ranges"] == "bytes"

    # Partial range
    r = await api_client.get(
        f"/videos/{video_id}/stream",
        headers={"Range": "bytes=0-15"},
    )
    assert r.status_code == 206
    assert r.headers["content-range"].startswith("bytes 0-15/")
    assert len(r.content) == 16


async def test_stream_video_bad_range(api_client, tiny_video: Path):
    with tiny_video.open("rb") as f:
        body = f.read()
    r = await api_client.post(
        "/videos",
        files={"file": ("t.mp4", body, "video/mp4")},
    )
    video_id = r.json()["video_id"]
    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    r = await api_client.get(
        f"/videos/{video_id}/stream",
        headers={"Range": "garbage=0-15"},
    )
    assert r.status_code == 400


async def test_segments_endpoint(api_client, tiny_video: Path):
    with tiny_video.open("rb") as f:
        r = await api_client.post(
            "/videos",
            files={"file": (tiny_video.name, f.read(), "video/mp4")},
        )
    video_id = r.json()["video_id"]
    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    r = await api_client.get(f"/videos/{video_id}/segments")
    assert r.status_code == 200
    body = r.json()
    assert body["video_id"] == video_id
    assert isinstance(body["segments"], list)
    assert len(body["segments"]) >= 1
    s0 = body["segments"][0]
    # Segments are ordered by segment_index ascending.
    indices = [s["segment_index"] for s in body["segments"]]
    assert indices == sorted(indices)
    assert s0["start"] >= 0
    assert s0["end"] > s0["start"]


async def test_segments_endpoint_404(api_client):
    r = await api_client.get("/videos/no-such-video/segments")
    assert r.status_code == 404


async def test_search_response_includes_video_title(api_client, tiny_video: Path):
    with tiny_video.open("rb") as f:
        r = await api_client.post(
            "/videos",
            files={"file": ("my-cool-video.mp4", f.read(), "video/mp4")},
        )
    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    r = await api_client.post("/search", json={"query": "x", "top_k": 5})
    hits = r.json()["hits"]
    assert hits
    assert all("video_title" in h for h in hits)
    assert any(h["video_title"] == "my-cool-video.mp4" for h in hits)


async def test_thumbnail_endpoint(api_client, tiny_video: Path):
    with tiny_video.open("rb") as f:
        r = await api_client.post(
            "/videos",
            files={"file": ("t.mp4", f.read(), "video/mp4")},
        )
    video_id = r.json()["video_id"]
    from jemon.services import get_job_queue
    await get_job_queue().wait_idle(timeout=60)

    r = await api_client.get(f"/videos/{video_id}/thumbnail")
    assert r.status_code == 200
    assert r.headers["content-type"] == "image/jpeg"
    assert len(r.content) > 0
