package com.vakedit.core.network.client

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.darwin.Darwin

actual fun createPlatformHttpClientEngineFactory(): HttpClientEngineFactory<*> = Darwin
