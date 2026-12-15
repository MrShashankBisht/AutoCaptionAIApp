package com.vakedit.core.network.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

expect fun createPlatformHttpClientEngineFactory(): HttpClientEngineFactory<*>

val vakeditNetworkJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
}

fun createVakEditHttpClient(
    engine: HttpClientEngine? = null,
    json: Json = vakeditNetworkJson
): HttpClient {
    val configure: io.ktor.client.HttpClientConfig<*>.() -> Unit = {
        install(ContentNegotiation) {
            json(json)
        }
        install(HttpTimeout) {
            requestTimeoutMillis = 120_000L
            connectTimeoutMillis = 15_000L
            socketTimeoutMillis = 120_000L
        }
        expectSuccess = false
    }
    return if (engine != null) {
        HttpClient(engine, configure)
    } else {
        HttpClient(createPlatformHttpClientEngineFactory(), configure)
    }
}
