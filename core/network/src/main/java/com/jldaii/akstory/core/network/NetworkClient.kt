package com.jldaii.akstory.core.network

import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/** 可复用的 Retrofit 客户端，业务协议与模型由数据模块提供。 */
class NetworkClient(
    baseUrl: String,
    json: Json,
    client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build(),
) {
    /** 同一服务地址共用 HTTP 连接池与 JSON 转换器。 */
    private val retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    /** 为调用方定义的 Retrofit 接口创建请求代理。 */
    fun <T : Any> create(service: Class<T>): T = retrofit.create(service)
}
