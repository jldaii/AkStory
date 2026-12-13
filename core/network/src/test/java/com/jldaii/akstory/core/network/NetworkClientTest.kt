package com.jldaii.akstory.core.network

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.http.GET

class NetworkClientTest {
    /** @property title 用于确认 UTF-8 和序列化转换器的测试字段。 */
    @Serializable
    data class Payload(val title: String)

    /** 用本机 HTTP 测试服务器验证真实 Retrofit 请求。 */
    interface TestApi {
        /** 获取相对路径下的测试文档。 */
        @GET("catalog.json")
        suspend fun read(): Payload
    }

    /** 验证基础路径拼接、双语 UTF-8 响应及未知字段兼容性。 */
    @Test
    fun decodesResponseAndRetainsBasePath() {
        MockWebServer().use { server ->
            server.start()
            server.enqueue(MockResponse.Builder().body("""{"title":"图鉴","other":1}""").build())
            val client = NetworkClient(server.url("/v1/").toString(), Json { ignoreUnknownKeys = true })
            val payload = runBlocking { client.create(TestApi::class.java).read() }
            assertEquals("图鉴", payload.title)
            assertEquals("/v1/catalog.json", server.takeRequest().url.encodedPath)
        }
    }
}
