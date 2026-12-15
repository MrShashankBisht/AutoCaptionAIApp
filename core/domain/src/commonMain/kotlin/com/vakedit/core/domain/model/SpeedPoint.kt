package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Single control point on a clip's speed ramp curve.
 *
 * [normalizedTime] spans `0.0f..1.0f` across the trimmed source clip.
 * [speedMultiplier] spans `0.125f..8.0f` (`1/8x`..`8x` per ADR-004).
 */
@Serializable
data class SpeedPoint(
    val normalizedTime: Float,
    val speedMultiplier: Float
) {
    init {
        require(normalizedTime in 0f..1f) {
            "normalizedTime must be in 0.0..1.0, was $normalizedTime"
        }
        require(speedMultiplier in MIN_SPEED..MAX_SPEED) {
            "speedMultiplier must be in $MIN_SPEED..$MAX_SPEED, was $speedMultiplier"
        }
    }

    companion object {
        const val MIN_SPEED = 0.125f
        const val MAX_SPEED = 8.0f
        const val DEFAULT_SPEED = 1.0f

        val QUICK_PRESET_FACTORS: List<Float> = listOf(
            0.125f, 0.25f, 0.5f, 1.0f, 2.0f, 4.0f, 8.0f
        )

        fun defaultCurve(speedMultiplier: Float = DEFAULT_SPEED): List<SpeedPoint> {
            val clamped = speedMultiplier.coerceIn(MIN_SPEED, MAX_SPEED)
            return listOf(
                SpeedPoint(0.0f, clamped),
                SpeedPoint(1.0f, clamped)
            )
        }
    }
}

/**
 * Built-in speed ramp curve presets matching Figma Frame 12 & Phase 4 specs.
 */
@Serializable
enum class SpeedPreset(
    val displayName: String,
    val points: List<SpeedPoint>
) {
    NORMAL(
        displayName = "Normal",
        points = listOf(
            SpeedPoint(0.0f, 1.0f),
            SpeedPoint(1.0f, 1.0f)
        )
    ),
    MONTAGE(
        displayName = "Montage",
        points = listOf(
            SpeedPoint(0.0f, 0.5f),
            SpeedPoint(0.25f, 2.0f),
            SpeedPoint(0.55f, 0.5f),
            SpeedPoint(0.8f, 3.0f),
            SpeedPoint(1.0f, 1.0f)
        )
    ),
    HERO(
        displayName = "Hero",
        points = listOf(
            SpeedPoint(0.0f, 2.5f),
            SpeedPoint(0.35f, 0.5f),
            SpeedPoint(0.65f, 0.5f),
            SpeedPoint(1.0f, 2.5f)
        )
    ),
    BULLET(
        displayName = "Bullet",
        points = listOf(
            SpeedPoint(0.0f, 4.0f),
            SpeedPoint(0.25f, 0.25f),
            SpeedPoint(0.75f, 0.25f),
            SpeedPoint(1.0f, 4.0f)
        )
    ),
    JUMP_CUT(
        displayName = "Jump Cut",
        points = listOf(
            SpeedPoint(0.0f, 1.0f),
            SpeedPoint(0.45f, 4.0f),
            SpeedPoint(0.55f, 4.0f),
            SpeedPoint(1.0f, 1.0f)
        )
    ),
    FLASH_IN(
        displayName = "Flash In",
        points = listOf(
            SpeedPoint(0.0f, 4.0f),
            SpeedPoint(0.3f, 1.0f),
            SpeedPoint(1.0f, 1.0f)
        )
    ),
    FLASH_OUT(
        displayName = "Flash Out",
        points = listOf(
            SpeedPoint(0.0f, 1.0f),
            SpeedPoint(0.7f, 1.0f),
            SpeedPoint(1.0f, 4.0f)
        )
    )
}
