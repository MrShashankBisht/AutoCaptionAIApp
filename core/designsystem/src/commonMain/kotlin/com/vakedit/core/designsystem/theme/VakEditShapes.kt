package com.vakedit.core.designsystem.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Corner radius tokens matching Figma Frames 1..15.
 */
@Immutable
data class VakEditShapes(
    val xs: CornerBasedShape = RoundedCornerShape(RadiusXs),
    val sm: CornerBasedShape = RoundedCornerShape(RadiusSm),
    val md: CornerBasedShape = RoundedCornerShape(RadiusMd),
    val lg: CornerBasedShape = RoundedCornerShape(RadiusLg),
    val dialog: CornerBasedShape = RoundedCornerShape(RadiusDialog),
    val pill: CornerBasedShape = RoundedCornerShape(RadiusPill),
    val dock: CornerBasedShape = RoundedCornerShape(RadiusDock),
    val circle: CornerBasedShape = CircleShape
) {
    companion object {
        val RadiusXs: Dp = 2.dp
        val RadiusSm: Dp = 8.dp
        val RadiusMd: Dp = 12.dp
        val RadiusLg: Dp = 15.dp
        val RadiusDialog: Dp = 18.dp
        val RadiusPill: Dp = 30.5.dp
        val RadiusDock: Dp = 43.5.dp
    }
}
