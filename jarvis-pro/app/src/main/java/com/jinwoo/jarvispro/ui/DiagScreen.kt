package com.jinwoo.jarvispro.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jinwoo.jarvispro.APP_VERSION_NAME
import com.jinwoo.jarvispro.JarvisRuntime
import com.jinwoo.jarvispro.data.CrashLogger
import com.jinwoo.jarvispro.ui.components.JarvisCard
import com.jinwoo.jarvispro.ui.components.PrimaryButton
import com.jinwoo.jarvispro.ui.components.SecondaryButton
import com.jinwoo.jarvispro.ui.components.SettingSwitch
import com.jinwoo.jarvispro.ui.theme.LocalJarvisPalette

@Composable
fun DiagScreen(banner: String?, onBanner: (String?) -> Unit) {
    val p = LocalJarvisPalette.current
    val context = LocalContext.current
    val diag = JarvisRuntime.diag
    val settings = JarvisRuntime.settings
    val snapshot by settings.snapshot.collectAsStateWithLifecycle()
    val version by diag.version.collectAsStateWithLifecycle()
    val lastSummary by diag.lastSummary.collectAsStateWithLifecycle()
    val lines = remember(version) { diag.lines() }
    var crash by remember { mutableStateOf<String?>(null) }
    var showFullCrash by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val last = CrashLogger.consume(context)
        if (!last.isNullOrBlank()) crash = last
    }

    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Text("진단", color = Color(p.text), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))

        if (!banner.isNullOrBlank()) {
            JarvisCard(modifier = Modifier.padding(bottom = 10.dp)) {
                Text(banner, color = Color(p.accentStrong), style = MaterialTheme.typography.bodyMedium)
            }
        }

        if (crash != null) {
            JarvisCard(modifier = Modifier.padding(bottom = 12.dp)) {
                Text("지난번 크래시 기록", color = Color(p.danger), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    crash!!.take(600) + if ((crash?.length ?: 0) > 600) "\n…" else "",
                    color = Color(p.text),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(
                        text = if (showFullCrash) "요약만 보기" else "전체 보기",
                        onClick = { showFullCrash = !showFullCrash },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = "기록 지우기",
                        onClick = {
                            crash = null
                            showFullCrash = false
                            onBanner("지난 크래시 기록을 지웠어요.")
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (showFullCrash) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        crash.orEmpty(),
                        color = Color(p.textDim),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }

        JarvisCard(modifier = Modifier.padding(bottom = 12.dp)) {
            SettingSwitch(
                title = "민감 원문 저장 제외",
                subtitle = "켜면 질문·답변 원문을 진단 로그 파일에 남기지 않고 글자 수만 기록해요.",
                checked = snapshot.diagExcludeSensitive,
                onCheckedChange = { settings.setDiagExcludeSensitive(it) },
            )
            Text(
                "최근 질문/답변 요약 (메모리에만 보관, 저장 안 함)",
                color = Color(p.accent),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                lastSummary ?: "아직 대화 기록이 없어요.",
                color = Color(p.text),
                style = MaterialTheme.typography.bodySmall,
            )
        }

        JarvisCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("진단 로그 (최근 ${lines.size}줄 / 최대 50줄)", color = Color(p.accent), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text("v$APP_VERSION_NAME", color = Color(p.textMuted), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(6.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(p.ground))
                    .padding(10.dp)
                    .horizontalScroll(rememberScrollState()),
            ) {
                Text(
                    if (lines.isEmpty()) "로그가 비어 있어요." else lines.joinToString("\n"),
                    color = Color(p.textDim),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton(
                    text = "로그 복사",
                    onClick = {
                        val text = "=== 자비스 v$APP_VERSION_NAME 진단 로그 ===\n" + lines.joinToString("\n")
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("jarvis_diag", text))
                            onBanner("진단 로그를 클립보드에 복사했어요.")
                        } else {
                            onBanner("클립보드를 열 수 없어요.")
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = lines.isNotEmpty(),
                )
                SecondaryButton(
                    text = "로그 지우기",
                    onClick = {
                        diag.clear()
                        onBanner("진단 로그를 지웠어요.")
                    },
                    modifier = Modifier.weight(1f),
                    enabled = lines.isNotEmpty(),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
