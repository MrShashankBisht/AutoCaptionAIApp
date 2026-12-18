package com.vakedit.core.network.client

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

actual fun createPlatformHttpClientEngineFactory(): HttpClientEngineFactory<*> = OkHttp
