package com.jinwoo.rokidhint.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jinwoo.rokidhint.core.HudFontScale
import com.jinwoo.rokidhint.core.HudRenderState

/** 로키드 마이크로 LED 초록 포인트. */
val HudGreen = Color(0xFF00FF66)
val HudGreenDim = Color(0xB300FF66)
val HudGreenCard = Color(0x2200FF66)

/**
 * 로키드 마이크로 LED 비율(480×640 세로 · 배경 #000000 · 포인트 #00FF66)의 모노크롬 그린 HUD 미리보기.
 *
 * - 상단: LIVE 상태 · 현재 주제(topic) · AI 한 줄 요약(summary)
 * - 중앙: AI 힌트 카드(카테고리 뱃지 + 핵심 1~2줄, 자동 페이드아웃은 [state] 의 cueVisible 로 제어)
 * - 하단: 실시간 자막(subtitle)
 * - 글자 크기([HudFontScale])와 밝기(0.25~1.0)를 그대로 반영한다.
 */
@Composable
fun RokidHudPreview(
    state: HudRenderState,
    fontScale: HudFontScale,
    brightness: Float,
    modifier: Modifier = Modifier,
    showFrame: Boolean = true,
    showIdleHint: Boolean = true,
) {
    BoxWithConstraints(
        modifier = modifier
            .aspectRatio(480f / 640f)
            .clip(RoundedCornerShape(if (showFrame) 18.dp else 0.dp))
            .background(Color.Black)
            .then(
                if (showFrame) {
                    Modifier.border(1.dp, Color(0xFF1C3A28), RoundedCornerShape(18.dp))
                } else {
                    Modifier
                }
            )
    ) {
        val k = maxWidth.value / 480f
        val s = fontScale.scale
        val dimAlpha = ((1f - brightness.coerceIn(0.25f, 1f)) * 0.72f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = (18f * k).dp, vertical = (16f * k).dp),
        ) {
            // ── 상단 상태 줄
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size((7f * k).dp)
                        .clip(CircleShape)
                        .background(if (state.live) HudGreen else HudGreen.copy(alpha = 0.4f))
                )
                Spacer(Modifier.width((6f * k).dp))
                Text(
                    text = if (state.live) "LIVE" else "STANDBY",
                    color = if (state.live) HudGreen else HudGreenDim,
                    fontSize = (11f * k).sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = state.footer,
                    color = HudGreenDim,
                    fontSize = (10f * k).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height((8f * k).dp))

            // ── 현재 주제 · AI 요약
            Text(
                text = state.topic.ifBlank { "대화 대기 중" },
                color = HudGreen,
                fontSize = (20f * s * k).sp,
                lineHeight = (26f * s * k).sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.summary.isNotBlank()) {
                Spacer(Modifier.height((4f * k).dp))
                Text(
                    text = state.summary,
                    color = HudGreenDim,
                    fontSize = (13.5f * s * k).sp,
                    lineHeight = (18f * s * k).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height((14f * k).dp))

            // ── AI 힌트 카드 (자동 페이드아웃)
            AnimatedVisibility(
                visible = state.cueVisible && state.cueText.isNotBlank(),
                enter = fadeIn(animationSpec = tween(220)),
                exit = fadeOut(animationSpec = tween(480)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape((12f * k).dp))
                        .background(HudGreenCard)
                        .border(1.dp, HudGreen.copy(alpha = 0.35f), RoundedCornerShape((12f * k).dp))
                        .padding((12f * k).dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape((6f * k).dp))
                                .background(HudGreen.copy(alpha = 0.18f))
                                .padding(horizontal = (7f * k).dp, vertical = (2f * k).dp),
                        ) {
                            Text(
                                text = state.cueCategory.ifBlank { "힌트" },
                                color = HudGreen,
                                fontSize = (11.5f * k).sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width((6f * k).dp))
                        Text(
                            text = "AI 힌트",
                            color = HudGreenDim,
                            fontSize = (10.5f * k).sp,
                        )
                    }
                    Spacer(Modifier.height((6f * k).dp))
                    Text(
                        text = state.cueText,
                        color = HudGreen,
                        fontSize = (19f * s * k).sp,
                        lineHeight = (25f * s * k).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!state.cueVisible && showIdleHint) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape((12f * k).dp))
                        .background(HudGreen.copy(alpha = 0.05f))
                        .border(1.dp, HudGreen.copy(alpha = 0.14f), RoundedCornerShape((12f * k).dp))
                        .padding(horizontal = (12f * k).dp, vertical = (14f * k).dp),
                ) {
                    Text(
                        text = "AI 힌트가 여기에 떠요",
                        color = HudGreen.copy(alpha = 0.42f),
                        fontSize = (13f * s * k).sp,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // ── 하단 실시간 자막
            if (state.subtitle.isNotBlank()) {
                Text(
                    text = state.subtitle,
                    color = HudGreen,
                    fontSize = (16f * s * k).sp,
                    lineHeight = (21f * s * k).sp,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (showIdleHint) {
                Text(
                    text = "실시간 자막이 여기에 표시돼요",
                    color = HudGreen.copy(alpha = 0.36f),
                    fontSize = (14f * s * k).sp,
                )
            }
            Spacer(Modifier.height((4f * k).dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "480×640 · #00FF66",
                    color = HudGreen.copy(alpha = 0.35f),
                    fontSize = (9.5f * k).sp,
                )
                Text(
                    text = "HUD 미리보기",
                    color = HudGreen.copy(alpha = 0.35f),
                    fontSize = (9.5f * k).sp,
                )
            }
        }

        // 밝기 오버레이
        if (dimAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = dimAlpha))
            )
        }
    }
}
