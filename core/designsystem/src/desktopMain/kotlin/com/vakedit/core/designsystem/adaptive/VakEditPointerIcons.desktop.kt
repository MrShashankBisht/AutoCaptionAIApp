package com.vakedit.core.designsystem.adaptive

import androidx.compose.ui.input.pointer.PointerIcon
import java.awt.Cursor

actual val vakeditHorizontalResizePointerIcon: PointerIcon =
    PointerIcon(Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR))

actual val vakeditVerticalResizePointerIcon: PointerIcon =
    PointerIcon(Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR))
