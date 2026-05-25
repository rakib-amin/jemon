package com.jemon.app.network

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class ApiClientTest {

    private lateinit var server: MockWebServer
    private lateinit var api: JemonApi

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = ApiClientFactory().build(server.url("/").toString())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `health returns parsed dto`() = runTest {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"status":"ok","embedder":"fake","vector_count":3}"""),
        )
        val h = api.health()
        assertEquals("ok", h.status)
        assertEquals("fake", h.embedder)
        assertEquals(3, h.vectorCount)
    }

    @Test
    fun `search parses video_title and posts top_k`() = runTest {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "query": "dog",
                      "hits": [{
                        "video_id": "v1",
                        "video_title": "vacation.mp4",
                        "segment_index": 0,
                        "start": 0.0,
                        "end": 2.0,
                        "score": 0.97,
                        "thumbnail_url": "http://x/t.jpg",
                        "stream_url": "http://x/s"
                      }]
                    }
                    """.trimIndent(),
                ),
        )
        val r = api.search(SearchRequestDto(query = "dog", topK = 5))
        assertEquals("dog", r.query)
        assertEquals(1, r.hits.size)
        assertEquals("v1", r.hits[0].videoId)
        assertEquals("vacation.mp4", r.hits[0].videoTitle)
        assertEquals(0.97, r.hits[0].score, 0.0001)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/search", recorded.path)
        val body = recorded.body.readUtf8()
        assert(body.contains("\"top_k\":5")) { "request body was: $body" }
    }

    @Test
    fun `search tolerates missing video_title`() = runTest {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {"query":"x","hits":[{
                      "video_id":"v","segment_index":0,"start":0.0,"end":1.0,"score":0.5,"stream_url":"http://x/s"
                    }]}
                    """.trimIndent(),
                ),
        )
        val r = api.search(SearchRequestDto(query = "x"))
        assertEquals("", r.hits[0].videoTitle)
    }

    @Test
    fun `listSegments parses segments`() = runTest {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "video_id": "v1",
                      "segments": [
                        {"video_id":"v1","segment_index":0,"start":0.0,"end":2.0,"thumbnail_url":"http://x/t.jpg"},
                        {"video_id":"v1","segment_index":1,"start":2.0,"end":4.0,"thumbnail_url":null}
                      ]
                    }
                    """.trimIndent(),
                ),
        )
        val r = api.listSegments("v1")
        assertEquals("v1", r.videoId)
        assertEquals(2, r.segments.size)
        assertEquals(0, r.segments[0].segmentIndex)
        assertEquals("http://x/t.jpg", r.segments[0].thumbnailUrl)
        assertEquals(null, r.segments[1].thumbnailUrl)

        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/videos/v1/segments", req.path)
    }

    @Test
    fun `job status accepts missing optional fields`() = runTest {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"video_id":"v","status":"ready","segment_count":4}"""),
        )
        val j = api.jobStatus("v")
        assertEquals("v", j.videoId)
        assertEquals("ready", j.status)
        assertEquals(4, j.segmentCount)
        assertEquals(null, j.errorMessage)
    }

    @Test
    fun `baseUrl missing trailing slash still works`() = runTest {
        val noSlash = server.url("/").toString().trimEnd('/')
        val api2 = ApiClientFactory().build(noSlash)
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"status":"ok","embedder":"x","vector_count":0}"""),
        )
        assertNotNull(api2.health())
    }
}
