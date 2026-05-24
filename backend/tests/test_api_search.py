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
