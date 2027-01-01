package com.jinwoo.jarvispro.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.jinwoo.jarvispro.core.EdgeSwipeBack
import androidx.compose.ui.unit.dp

/**
 * 화면 왼쪽 끝 28dp에서 오른쪽으로 스와이프하면 [onBack]을 부른다(아이폰식 뒤로가기).
 * 투명 오버레이라 본문 스크롤·탭을 방해하지 않는다.
 */
@Composable
fun EdgeSwipeBackContainer(
    onBack: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val edgeWidth = EdgeSwipeBack.EDGE_WIDTH_DP.dp
    val edgePx = with(density) { edgeWidth.toPx() }
    val thresholdPx = with(density) { EdgeSwipeBack.TRIGGER_DISTANCE_DP.dp.toPx() }
    val latestOnBack by rememberUpdatedState(onBack)

    Box(modifier = modifier.fillMaxSize()) {
        content()
        if (enabled) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(edgeWidth)
                    .pointerInput(enabled, edgePx, thresholdPx) {
                        var startX = 0f
                        var totalDx = 0f
                        var consumed = false
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                startX = offset.x
                                totalDx = 0f
                                consumed = false
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                if (consumed) return@detectHorizontalDragGestures
                                totalDx += dragAmount
                                if (EdgeSwipeBack.shouldTrigger(startX, edgePx, totalDx, thresholdPx)) {
                                    consumed = true
                                    latestOnBack()
                                }
                            },
                        )
                    },
            )
        }
    }
}
