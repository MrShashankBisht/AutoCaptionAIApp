package com.vakedit.server.whisper

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties(prefix = "vakedit.whisper")
data class WhisperProperties(
    val baseUrl: String = "http://host.docker.internal:8201/api/v1",
    val apiKey: String = "",
    val serviceEmail: String = "",
    val servicePassword: String = "",
    val defaultModel: String = "",
    val timeoutSeconds: Long = 120,
    val pollIntervalMs: Long = 1000,
    val maxPollSeconds: Long = 300
)
