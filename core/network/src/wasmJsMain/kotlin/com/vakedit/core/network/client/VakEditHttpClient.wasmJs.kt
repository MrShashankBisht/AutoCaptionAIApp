package com.vakedit.core.network.client

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.js.Js

actual fun createPlatformHttpClientEngineFactory(): HttpClientEngineFactory<*> = Js
