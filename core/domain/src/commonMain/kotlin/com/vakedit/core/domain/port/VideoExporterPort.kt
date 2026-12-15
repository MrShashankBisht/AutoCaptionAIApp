package com.vakedit.core.domain.port

import com.vakedit.core.domain.model.VideoProject
import kotlinx.coroutines.flow.Flow

enum class ExportResolution(val label: String, val width: Int, val height: Int) {
    HD_720P("720p", 720, 1280),
    FHD_1080P("1080p", 1080, 1920),
    UHD_4K("4K", 2160, 3840)
}

enum class ExportFps(val value: Int) {
    FPS_24(24),
    FPS_30(30),
    FPS_60(60)
}

data class ExportConfig(
    val resolution: ExportResolution = ExportResolution.FHD_1080P,
    val fps: ExportFps = ExportFps.FPS_30,
    val outputFileName: String
)

sealed interface ExportProgress {
    data object Idle : ExportProgress
    data class Preparing(val step: String) : ExportProgress
    data class Rendering(val progress: Float) : ExportProgress
    data class Completed(val outputUri: String, val durationMs: Long) : ExportProgress
    data class Failed(val reason: String, val cause: Throwable? = null) : ExportProgress
    data object Cancelled : ExportProgress
}

interface VideoExporterPort {
    /**
     * Renders the multi-clip project (trims, speed ramps, .cube 3D LUTs,
     * rasterized text layers, and mixed music/SFX audio) offline to local gallery storage.
     */
    fun exportProject(project: VideoProject, config: ExportConfig): Flow<ExportProgress>
    fun cancelExport()
}
