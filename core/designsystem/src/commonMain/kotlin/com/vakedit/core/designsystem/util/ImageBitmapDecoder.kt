package com.vakedit.core.designsystem.util

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Decodes encoded PNG/JPEG bytes (e.g. from [com.vakedit.core.domain.port.ExtractedFrame])
 * into a Compose [ImageBitmap], returning `null` if decoding fails.
 */
expect fun ByteArray.toImageBitmapOrNull(): ImageBitmap?
