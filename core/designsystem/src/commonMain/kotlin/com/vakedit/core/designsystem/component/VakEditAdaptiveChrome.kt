package com.vakedit.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vakedit.core.designsystem.adaptive.vakeditHorizontalResizePointerIcon
import com.vakedit.core.designsystem.adaptive.vakeditVerticalResizePointerIcon
import com.vakedit.core.designsystem.theme.VakEditTheme

/**
 * Adds desktop/web pointer hover highlight and hand cursor without altering mobile touch behavior.
 */
fun Modifier.vakeditInteractiveHover(
    shape: Shape? = null,
    enabled: Boolean = true,
    pointerIcon: PointerIcon = PointerIcon.Hand
): Modifier = composed {
    if (!enabled) return@composed this
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val resolvedShape = shape ?: shapes.sm
    this
        .pointerHoverIcon(pointerIcon)
        .hoverable(interactionSource = interactionSource)
        .then(
            if (isHovered) {
                Modifier.border(1.dp, colors.accentPurple.copy(alpha = 0.55f), resolvedShape)
            } else {
                Modifier
            }
        )
}

/**
 * Attaches a right-click (secondary mouse button) listener for desktop/web context menus.
 */
fun Modifier.vakeditSecondaryClick(
    key: Any? = Unit,
    onSecondaryClick: () -> Unit
): Modifier = pointerInput(key) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                event.changes.forEach { it.consume() }
                onSecondaryClick()
            }
        }
    }
}

/**
 * Draggable split-pane divider with resize pointer cursor and hover accent feedback
 * for the 3-pane widescreen NLE workspace.
 */
@Composable
fun VakEditSplitDivider(
    isVerticalBar: Boolean,
    onDragDeltaPx: (Float) -> Unit,
    modifier: Modifier = Modifier,
    thickness: Dp = 6.dp
) {
    val colors = VakEditTheme.colors
    val shapes = VakEditTheme.shapes
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val barColor: Color = if (isHovered) colors.accentPurple else colors.borderSubtle

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .then(
                if (isVerticalBar) {
                    Modifier.fillMaxHeight().width(thickness)
                } else {
                    Modifier.fillMaxWidth().height(thickness)
                }
            )
            .pointerHoverIcon(
                if (isVerticalBar) vakeditHorizontalResizePointerIcon
                else vakeditVerticalResizePointerIcon
            )
            .hoverable(interactionSource = interactionSource)
            .pointerInput(isVerticalBar) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDeltaPx(if (isVerticalBar) dragAmount.x else dragAmount.y)
                }
            }
    ) {
        Box(
            modifier = if (isVerticalBar) {
                Modifier
                    .fillMaxHeight()
                    .width(if (isHovered) 2.dp else 1.dp)
                    .background(barColor)
            } else {
                Modifier
                    .fillMaxWidth()
                    .height(if (isHovered) 2.dp else 1.dp)
                    .background(barColor)
            }
        )
        Box(
            modifier = Modifier
                .then(
                    if (isVerticalBar) {
                        Modifier.width(3.dp).height(28.dp)
                    } else {
                        Modifier.width(28.dp).height(3.dp)
                    }
                )
                .background(
                    color = if (isHovered) colors.accentPurple else colors.surfaceControlPill,
                    shape = shapes.pill
                )
        )
    }
}
