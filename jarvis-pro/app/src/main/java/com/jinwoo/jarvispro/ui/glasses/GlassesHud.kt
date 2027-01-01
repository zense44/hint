package com.jinwoo.jarvispro.ui.glasses

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jinwoo.jarvispro.core.JarvisPalette
import com.jinwoo.jarvispro.core.LevelMath
import com.jinwoo.jarvispro.core.TiltReading
import com.jinwoo.jarvispro.ui.theme.LocalJarvisPalette
import com.jinwoo.jarvispro.voice.SessionState

/**
 * 안경 HUD 화면 (Android XR Projected 디스플레이용, 휴대폰 미리보기에서도 같은 모습).
 * 글자가 작으면 안경에서 못 읽기 때문에 상태 24~30sp·답변 22sp로 크게 표시한다.
 */
@Composable
fun GlassesHud(
    state: SessionState,
    lastAnswer: String?,
    levelOn: Boolean,
    levelReading: TiltReading,
    zeroRoll: Float,
    zeroPitch: Float,
    audioOnly: Boolean,
    projectedConnected: Boolean,
    deviceName: String?,
    listening: Boolean,
    message: String?,
    onCamera: () -> Unit,
    onToggleLevel: () -> Unit,
    onLevelZero: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onExit: () -> Unit,
) {
    val p = LocalJarvisPalette.current

    if (audioOnly) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("오디오 전용 절전", color = Color(p.textDim), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "‘화면 켜’라고 말하면 HUD가 돌아와요",
                    color = Color(p.textMuted),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(p.ground))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        // 상단: 로고 + 연결 상태
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("자비스", color = Color(p.accent), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(12.dp))
            Text(
                when {
                    projectedConnected -> deviceName?.let { "안경 연결됨 · $it" } ?: "안경 연결됨"
                    else -> if (listening) "휴대폰 화면 · 듣는 중" else "휴대폰 화면"
                },
                color = if (projectedConnected) Color(p.success) else Color(p.textDim),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (listening) "● LIVE" else "○",
                color = if (listening) Color(p.success) else Color(p.textMuted),
                style = MaterialTheme.typography.labelMedium,
            )
        }

        if (!message.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                message,
                color = Color(p.accentStrong),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(p.accentBg))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }

        // 가운데: 상태 + 답변
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                state.label,
                color = when (state) {
                    is SessionState.Error -> Color(p.danger)
                    is SessionState.Listening -> Color(p.success)
                    else -> Color(p.accent)
                },
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(10.dp))
            when (state) {
                is SessionState.Speaking -> Text(
                    text = state.text,
                    color = Color(p.text),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                is SessionState.Thinking -> {
                    Text(
                        text = state.query,
                        color = Color(p.textDim),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(text = "…", color = Color(p.accent), style = MaterialTheme.typography.headlineMedium)
                }
                is SessionState.Listening -> Text(
                    text = state.hint,
                    color = Color(p.text),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                is SessionState.Error -> Text(
                    text = state.message,
                    color = Color(p.danger),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                SessionState.Standby -> Text(
                    text = "‘자비스’ 또는 ‘헤이 자비스’라고 불러 보세요",
                    color = Color(p.textDim),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                SessionState.Paused -> Text(
                    text = "잠시 멈췄어요",
                    color = Color(p.textDim),
                    style = MaterialTheme.typography.bodyMedium,
                )
                SessionState.Idle -> Text(
                    text = "호출어를 기다리고 있어요",
                    color = Color(p.textDim),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (!lastAnswer.isNullOrBlank() && state !is SessionState.Speaking) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "최근 답변 · $lastAnswer",
                    color = Color(p.textMuted),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                )
            }
        }

        if (levelOn) {
            LevelOverlay(reading = levelReading, zeroRoll = zeroRoll, zeroPitch = zeroPitch)
            Spacer(Modifier.height(10.dp))
        }

        // 하단 터치 버튼 (안경 터치패드/휴대폰 미리보기 공용)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton("카메라", Modifier.weight(1f), onCamera, p)
            HudButton(if (levelOn) "수평계 끄기" else "수평계", Modifier.weight(1f), onToggleLevel, p)
            HudButton("영점", Modifier.weight(1f), onLevelZero, p)
            HudButton("절전", Modifier.weight(1f), onToggleAudioOnly, p)
            HudButton("종료", Modifier.weight(1f), onExit, p)
        }
    }
}

@Composable
private fun HudButton(text: String, modifier: Modifier, onClick: () -> Unit, p: JarvisPalette) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(p.elevated))
            .border(1.dp, Color(p.border), RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color(p.text), style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun LevelOverlay(reading: TiltReading, zeroRoll: Float, zeroPitch: Float) {
    val p = LocalJarvisPalette.current
    val adjusted = LevelMath.applyZero(reading, zeroRoll, zeroPitch)
    val leveled = LevelMath.isLevel(adjusted)
    val bubbleColor = if (leveled) Color(p.success) else Color(p.accent)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(width = 300.dp, height = 84.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(p.elevated))
                .border(1.dp, Color(p.border), RoundedCornerShape(16.dp)),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cy = size.height / 2f
                val margin = 22f
                val lineColor = Color(p.border)
                drawLine(lineColor, Offset(margin, cy), Offset(size.width - margin, cy), strokeWidth = 3f)
                drawLine(Color(p.textMuted), Offset(size.width / 2f, cy - 14f), Offset(size.width / 2f, cy + 14f), strokeWidth = 3f)
                val fraction = (adjusted.rollDeg / 45f).coerceIn(-1f, 1f)
                val cx = size.width / 2f + fraction * (size.width / 2f - margin - 6f)
                drawCircle(bubbleColor, radius = 15f, center = Offset(cx, cy))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "좌우 ${LevelMath.formatAngle(adjusted.rollDeg)} · 앞뒤 ${LevelMath.formatAngle(adjusted.pitchDeg)}" + if (leveled) " · 수평" else "",
            color = bubbleColor,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
