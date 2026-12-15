package com.vakedit.core.designsystem.adaptive

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class VakEditMenuCommand {
    NEW_PROJECT,
    OPEN_PROJECTS,
    EXPORT,
    UNDO,
    REDO,
    SPLIT_AT_PLAYHEAD,
    DELETE_SELECTED,
    TOGGLE_PLAY_PAUSE,
    TOGGLE_SAFE_AREA,
    TOGGLE_FULLSCREEN,
    OPEN_PREVIEW_CATALOG
}

class VakEditCommandBus {
    private val _commands = MutableSharedFlow<VakEditMenuCommand>(extraBufferCapacity = 32)
    val commands: SharedFlow<VakEditMenuCommand> = _commands.asSharedFlow()

    fun emit(command: VakEditMenuCommand) {
        _commands.tryEmit(command)
    }
}

val LocalVakEditCommandBus = staticCompositionLocalOf<VakEditCommandBus?> { null }
