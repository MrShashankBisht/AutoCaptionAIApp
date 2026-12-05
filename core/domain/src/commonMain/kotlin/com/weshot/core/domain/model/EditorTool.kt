package com.weshot.core.domain.model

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
 * Open/Closed sealed hierarchy of active editor tool sub-panels.
 * Plugging a new tool leaves the core timeline math untouched.
 */
sealed interface EditorTool {
    data object None : EditorTool
    data object Canvas : EditorTool
    data object Filter : EditorTool
    data object Speed : EditorTool
    data class Text(val activeSubTab: TextSubTab = TextSubTab.TEXT) : EditorTool
    data class Audio(val isSfxMode: Boolean = false) : EditorTool
}
