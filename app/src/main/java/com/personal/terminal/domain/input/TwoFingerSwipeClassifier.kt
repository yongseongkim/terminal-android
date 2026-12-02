package com.personal.terminal.domain.input

import kotlin.math.abs

enum class SwipeDirection {
    LEFT,
    RIGHT,
}

/**
 * 반대 방향으로 벌어지는 핀치 줌과 구분하기 위해,
 * 두 손가락이 같은 가로 방향으로 임계값을 초과해 이동하고 수직 이동의 1.8배를 넘을 때만 스와이프로 판정한다.
 */
object TwoFingerSwipeClassifier {
    const val MIN_HORIZONTAL_TO_VERTICAL_RATIO = 1.8f

    fun classify(
        dx1: Float,
        dy1: Float,
        dx2: Float,
        dy2: Float,
        thresholdPx: Float,
    ): SwipeDirection? {
        val sameHorizontalDirection = (dx1 > 0f && dx2 > 0f) || (dx1 < 0f && dx2 < 0f)
        if (!sameHorizontalDirection) return null

        val avgDx = (dx1 + dx2) / 2f
        val avgDy = (dy1 + dy2) / 2f
        if (abs(avgDx) <= thresholdPx) return null
        if (abs(avgDx) <= abs(avgDy) * MIN_HORIZONTAL_TO_VERTICAL_RATIO) return null

        return if (avgDx < 0f) SwipeDirection.LEFT else SwipeDirection.RIGHT
    }
}
