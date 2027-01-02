package com.vakedit.core.mediaengine.timeline

import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.TransitionAlignment
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase

/**
 * Computed transition overlap window between two adjacent timeline clips (`leftClip` -> `rightClip`).
 */
data class TransitionWindow(
    val leftIndex: Int,
    val rightIndex: Int,
    val leftClip: VideoClip,
    val rightClip: VideoClip,
    val leftDurationMs: Long,
    val rightDurationMs: Long,
    val cutPositionMs: Long,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val transition: ClipTransition
) {
    val spanMs: Long
        get() = (windowEndMs - windowStartMs).coerceAtLeast(1L)

    fun rawProgressAt(positionMs: Long): Float =
        ((positionMs - windowStartMs).toFloat() / spanMs.toFloat()).coerceIn(0f, 1f)
}

/**
 * Pure Kotlin helper computing transition windows across adjacent clip pairs for
 * [TimelineScheduler], audio crossfaders, and all platform preview/export renderers.
 */
object TransitionTimelineMath {

    fun computeTransitionWindows(
        normalizedClips: List<VideoClip>,
        evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
    ): List<TransitionWindow> {
        if (normalizedClips.size < 2) return emptyList()
        val durations = normalizedClips.map { evaluateSpeedCurve.calculateEffectiveDurationMs(it) }
        val windows = ArrayList<TransitionWindow>()

        for (i in 0 until normalizedClips.lastIndex) {
            val left = normalizedClips[i]
            val right = normalizedClips[i + 1]
            if (left.isHidden || right.isHidden) continue
            val transition = left.transitionOut
            if (transition.type == TransitionType.NONE) continue

            val durLeft = durations[i].coerceAtLeast(1L)
            val durRight = durations[i + 1].coerceAtLeast(1L)
            val cutMs = left.timelineStartMs + durLeft
            val requestedDur = transition.durationMs.coerceAtLeast(100L)

            val prevHasRightExtension = i > 0 &&
                normalizedClips[i - 1].transitionOut.type != TransitionType.NONE &&
                normalizedClips[i - 1].transitionOut.alignment != TransitionAlignment.END
            val nextHasLeftExtension = i + 1 < normalizedClips.lastIndex &&
                right.transitionOut.type != TransitionType.NONE &&
                right.transitionOut.alignment != TransitionAlignment.START

            val maxBefore = if (prevHasRightExtension) (durLeft / 2L).coerceAtLeast(50L) else durLeft
            val maxAfter = if (nextHasLeftExtension) (durRight / 2L).coerceAtLeast(50L) else durRight

            val (windowStartMs, windowEndMs) = when (transition.alignment) {
                TransitionAlignment.CENTER_AT_CUT -> {
                    val halfBefore = minOf(requestedDur / 2L, maxBefore)
                    val halfAfter = minOf(requestedDur - requestedDur / 2L, maxAfter)
                    (cutMs - halfBefore) to (cutMs + halfAfter)
                }
                TransitionAlignment.START -> {
                    val span = minOf(requestedDur, maxAfter)
                    cutMs to (cutMs + span)
                }
                TransitionAlignment.END -> {
                    val span = minOf(requestedDur, maxBefore)
                    (cutMs - span) to cutMs
                }
            }

            if (windowEndMs > windowStartMs) {
                windows += TransitionWindow(
                    leftIndex = i,
                    rightIndex = i + 1,
                    leftClip = left,
                    rightClip = right,
                    leftDurationMs = durLeft,
                    rightDurationMs = durRight,
                    cutPositionMs = cutMs,
                    windowStartMs = windowStartMs,
                    windowEndMs = windowEndMs,
                    transition = transition
                )
            }
        }
        return windows
    }

    fun findActiveWindow(
        windows: List<TransitionWindow>,
        positionMs: Long
    ): TransitionWindow? = windows.firstOrNull { positionMs in it.windowStartMs until it.windowEndMs }

    fun findActiveWindow(
        normalizedClips: List<VideoClip>,
        positionMs: Long,
        evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
    ): TransitionWindow? = findActiveWindow(computeTransitionWindows(normalizedClips, evaluateSpeedCurve), positionMs)
}
