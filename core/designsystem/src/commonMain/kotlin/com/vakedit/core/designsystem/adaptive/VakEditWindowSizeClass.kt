package com.vakedit.core.designsystem.adaptive

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Adaptive layout size classes shared across `:core:designsystem`, `:feature:projects`,
 * and `:feature:editor` so screens adapt seamlessly from portrait mobile to desktop/web widescreen
 * without forking feature screens.
 */
enum class VakEditWindowSizeClass {
    /** Width < 600.dp (mobile portrait / narrow window). */
    Compact,

    /** Width 600.dp..839.dp (foldable / tablet portrait / split window). */
    Medium,

    /** Width >= 840.dp (desktop / web widescreen NLE 3-pane workspace). */
    Expanded
}

val LocalVakEditWindowSizeClass = staticCompositionLocalOf { VakEditWindowSizeClass.Compact }

fun calculateVakEditWindowSizeClass(width: Dp): VakEditWindowSizeClass = when {
    width >= 840.dp -> VakEditWindowSizeClass.Expanded
    width >= 600.dp -> VakEditWindowSizeClass.Medium
    else -> VakEditWindowSizeClass.Compact
}

@Composable
fun ProvideVakEditWindowSizeClass(
    modifier: Modifier = Modifier,
    overrideSizeClass: VakEditWindowSizeClass? = null,
    content: @Composable () -> Unit
) {
    if (overrideSizeClass != null) {
        CompositionLocalProvider(LocalVakEditWindowSizeClass provides overrideSizeClass) {
            content()
        }
        return
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val sizeClass = calculateVakEditWindowSizeClass(maxWidth)
        CompositionLocalProvider(LocalVakEditWindowSizeClass provides sizeClass) {
            content()
        }
    }
}
