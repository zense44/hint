package com.jinwoo.jarvispro.core

/**
 * 아이폰식 왼쪽 끝 → 오른쪽 스와이프 뒤로가기 제스처의 순수 판정 규칙 (JVM 단위 테스트 대상).
 * 진우님 기본 규칙: 모든 Android 앱에 이 제스처를 기본으로 넣는다.
 */
object EdgeSwipeBack {
    const val EDGE_WIDTH_DP = 28f
    const val TRIGGER_DISTANCE_DP = 56f

    fun shouldTrigger(
        startXpx: Float,
        edgeWidthPx: Float,
        totalDxPx: Float,
        thresholdPx: Float,
    ): Boolean = startXpx >= 0f &&
        edgeWidthPx > 0f &&
        startXpx <= edgeWidthPx &&
        thresholdPx > 0f &&
        totalDxPx >= thresholdPx

    fun progress(totalDxPx: Float, thresholdPx: Float): Float = when {
        thresholdPx <= 0f -> 0f
        else -> (totalDxPx / thresholdPx).coerceIn(0f, 1f)
    }
}
