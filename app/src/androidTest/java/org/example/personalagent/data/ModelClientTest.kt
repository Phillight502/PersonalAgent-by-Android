package org.example.personalagent.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.example.personalagent.data.remote.ModelClient
import org.example.personalagent.domain.provider.ModelErrorCategory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: ModelClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = ModelClient(endpointResolver = { it })
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun enqueueSuccess() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("""{"choices":[{"message":{"content":"ok"}}]}""")
        )
    }

    @Test
    fun successfulResponseSendsBearerAndModel() = runBlocking {
        enqueueSuccess()
        val result = client.testConnection(
            baseUrl = server.url("/v1/chat/completions").toString(),
            apiKey = "sk-test",
            model = "test-model"
        )
        assertTrue(result.success)
        val request = server.takeRequest()
        assertEquals("Bearer sk-test", request.getHeader("Authorization"))
        assertTrue(request.body.readUtf8().contains("test-model"))
    }

    @Test
    fun unauthorizedIsClassifiedAsAuth() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"message":"invalid api key"}}""")
        )
        val result = client.testConnection(
            server.url("/v1/chat/completions").toString(), "bad", "model"
        )
        assertEquals(ModelErrorCategory.AUTH, result.category)
        assertTrue(result.message.contains("invalid api key"))
    }

    @Test
    fun rateLimitAndServerErrorAreClassified() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))
        val rate = client.testConnection(server.url("/v1/chat/completions").toString(), "k", "m")
        assertEquals(ModelErrorCategory.RATE_LIMIT, rate.category)

        server.enqueue(MockResponse().setResponseCode(503).setBody("{}"))
        val serverError = client.testConnection(
            server.url("/v1/chat/completions").toString(), "k", "m"
        )
        assertEquals(ModelErrorCategory.SERVER, serverError.category)
    }

    @Test
    fun malformedSuccessBodyIsParseError() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("not-json"))
        val result = client.testConnection(
            server.url("/v1/chat/completions").toString(), "k", "m"
        )
        assertEquals(ModelErrorCategory.PARSE, result.category)
    }
}