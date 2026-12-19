package com.vakedit.core.domain.model

/**
 * Sub-tabs inside the Text editor panel (Figma Frames 9, 10, 14, 15).
 */
enum class TextSubTab(val label: String) {
    TEXT("Text"),
    ALIGN("Align"),
    COLOR("Color"),
    EASING("Easing"),
    STYLE("Style")
}

/**
 * Sub-tabs inside the Video Overlay editor panel.
 */
enum class VideoOverlaySubTab(val label: String) {
    SETTINGS("Settings"),
    AUDIO("Audio"),
    FILTER("Filter"),
    SPEED("Speed"),
    ANIMATE("Animate")
}

/**
 * Audio source browser tabs inside the Audio editor panel.
 */
enum class AudioPanelTab(val label: String) {
    MUSIC("Music"),
    EFFECT("Effect"),
    DEVICE("Device")
}

/**
 * Open/Closed sealed hierarchy of active editor tool sub-panels.
 * Plugging a new tool leaves the core timeline math untouched.
 */
sealed interface EditorTool {
    data object None : EditorTool
    data object Canvas : EditorTool
    data object Filter : EditorTool
    data object Speed : EditorTool
    data class Text(val activeSubTab: TextSubTab = TextSubTab.TEXT) : EditorTool
    data class Audio(
        val isSfxMode: Boolean = false,
        val activeTab: AudioPanelTab = if (isSfxMode) AudioPanelTab.EFFECT else AudioPanelTab.MUSIC
    ) : EditorTool
    data class Overlay(val activeSubTab: VideoOverlaySubTab = VideoOverlaySubTab.SETTINGS) : EditorTool
    data object Keyframe : EditorTool
    data object Transition : EditorTool
    data object Mask : EditorTool
    data object Blend : EditorTool
    data object ProColor : EditorTool
    data object Effects : EditorTool
    data object ChromaKey : EditorTool
    data object Reframe : EditorTool
    data object ProAudio : EditorTool
    data object Stickers : EditorTool
    data object AiTools : EditorTool
    data object VersionHistory : EditorTool
    data object BatchExport : EditorTool
}
