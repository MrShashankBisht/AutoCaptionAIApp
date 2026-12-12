package com.weshot.core.designsystem.adaptive

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

enum class WeshotMenuCommand {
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

class WeshotCommandBus {
    private val _commands = MutableSharedFlow<WeshotMenuCommand>(extraBufferCapacity = 32)
    val commands: SharedFlow<WeshotMenuCommand> = _commands.asSharedFlow()

    fun emit(command: WeshotMenuCommand) {
        _commands.tryEmit(command)
    }
}

val LocalWeshotCommandBus = staticCompositionLocalOf<WeshotCommandBus?> { null }
