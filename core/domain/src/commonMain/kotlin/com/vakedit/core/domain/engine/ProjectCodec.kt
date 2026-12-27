package com.vakedit.core.domain.engine

import com.vakedit.core.domain.model.VideoProject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object ProjectCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(project: VideoProject): String = json.encodeToString(project)
    fun decode(raw: String): VideoProject = json.decodeFromString(raw)
}
