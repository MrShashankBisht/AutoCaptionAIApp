package com.vakedit.feature.editor.util

import androidx.compose.ui.graphics.ImageBitmap
import com.vakedit.core.designsystem.util.toImageBitmapOrNull as decodeDesignSystemImageBitmap

/**
 * Decodes encoded PNG/JPEG bytes into a Compose [ImageBitmap], returning `null` if decoding fails.
 */
fun ByteArray.toImageBitmapOrNull(): ImageBitmap? = decodeDesignSystemImageBitmap()
