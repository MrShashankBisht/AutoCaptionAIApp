package com.weshot.core.designsystem.adaptive

import androidx.compose.ui.input.pointer.PointerIcon
import java.awt.Cursor

actual val weshotHorizontalResizePointerIcon: PointerIcon =
    PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR))

actual val weshotVerticalResizePointerIcon: PointerIcon =
    PointerIcon(Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR))
