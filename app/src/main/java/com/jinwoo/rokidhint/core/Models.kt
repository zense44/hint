package com.jinwoo.rokidhint.core

import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/** 앱 전체에서 쓰는 상수. */
object HudSpec {
    const val SCREEN_WIDTH = 480
    const val SCREEN_HEIGHT = 640
    const val BACKGROUND = "#FF000000"
    const val GREEN = "#FF00FF66"
    const val GREEN_DIM = "#B300FF66"
    const val GREEN_CARD = "#2200FF66"
    const val GREEN_TRANSPARENT = "#00000000"
    const val DEFAULT_CUE_DURATION_SEC = 8
    val DURATION_OPTIONS: List<Int> = listOf(3, 5, 8, 12, 15)
    const val MIN_CUE_DURATION_SEC = 1
    const val MAX_CUE_DURATION_SEC = 15

    const val DEFAULT_MODEL = "gemini-3.8-flash"
    val MODEL_CHIPS: List<String> = listOf("gemini-3.8-flash", "gemini-2.5-flash", "gemini-2.5-pro")
    const val MAX_OUTPUT_TOKENS = 2048
    const val TEST_MAX_OUTPUT_TOKENS = 1024
}

object AppInfo {
    const val APP_NAME = "로키드 힌트"
    const val VERSION_NAME = "1.0.0"
    const val VERSION_CODE = 1
    const val PACKAGE_NAME = "com.jinwoo.rokidhint"
}

object Ids {
    private val counter = AtomicLong(0L)

    fun newId(prefix: String): String =
        "${prefix}_${System.currentTimeMillis().toString(36)}_${counter.incrementAndGet().toString(36)}"
}

/** 7대 AI Cue 카테고리 — Even G2 의 Conversate 힌트 분류를 그대로 옮겼다. */
enum class CueCategory(
    val id: String,
    val label: String,
    val english: String,
    val description: String,
    val shortBadge: String,
) {
    KNOWLEDGE("knowledge", "지식", "Knowledge", "개념 설명", "지"),
    EXPRESSION("expression", "표현", "Expression", "답변 추천", "표"),
    VERIFY("verify", "검증", "Verify", "팩트체크", "검"),
    UNDERSTAND("understand", "이해", "Understand", "배경·인물", "이"),
    MEMORY("memory", "기억", "Memory", "이전 맥락", "기"),
    CALCULATION("calculation", "계산", "Calculation", "수치·단위", "계"),
    ACTION("action", "실행", "Action", "액션 아이템", "실");

    companion object {
        private val aliases: Map<String, CueCategory> = buildMap {
            for (c in CueCategory.entries) {
                put(c.id, c)
                put(c.label, c)
                put(c.english.lowercase(Locale.ROOT), c)
                put(c.shortBadge, c)
            }
            // Gemini 가 가끔 영문 별칭을 돌려줘도 받도록 맞춰 둔다.
            listOf("fact", "factcheck", "fact_check", "fact-check", "verification", "check").forEach { put(it, VERIFY) }
            listOf("answer", "reply", "response", "phrasing", "suggestion", "wording").forEach { put(it, EXPRESSION) }
            listOf("concept", "definition", "info", "explain", "explanation").forEach { put(it, KNOWLEDGE) }
            listOf("context", "background", "person", "people", "relationship", "who").forEach { put(it, UNDERSTAND) }
            listOf("recall", "previous", "history", "prior", "context_memory", "earlier").forEach { put(it, MEMORY) }
            listOf("math", "number", "numbers", "numeric", "unit", "units", "calc").forEach { put(it, CALCULATION) }
            listOf("todo", "todos", "follow_up", "followup", "next", "action_item", "actionitem", "task", "tasks").forEach { put(it, ACTION) }
        }

        fun fromRaw(raw: String?): CueCategory? {
            val key = raw?.trim()?.lowercase(Locale.ROOT)?.replace(" ", "") ?: return null
            if (key.isEmpty()) return null
            aliases[key]?.let { return it }
            // "검증(팩트체크)"처럼 꼬리표가 붙은 경우까지 관대하게 찾는다.
            return aliases.entries.firstOrNull { (alias, _) ->
                alias.length >= 2 && key.contains(alias)
            }?.value
        }
    }
}

/** 사전 노트 제한 · 제목 정리. */
object PrepNotes {
    const val MAX_CHARS = 5000
    const val MAX_TITLE_CHARS = 80

    fun limit(content: String): String =
        if (content.length <= MAX_CHARS) content else content.take(MAX_CHARS)

    fun wasTruncated(original: String): Boolean = original.length > MAX_CHARS

    fun countLabel(content: String): String {
        val n = content.length.coerceAtMost(MAX_CHARS)
        return String.format(Locale.KOREA, "%,d / %s자", n, String.format(Locale.KOREA, "%,d", MAX_CHARS))
    }

    fun cleanTitle(raw: String?): String =
        raw?.trim().orEmpty().ifBlank { "제목 없는 노트" }.take(MAX_TITLE_CHARS)

    fun titleFromFileName(fileName: String?): String {
        val base = fileName
            ?.substringAfterLast('/')
            ?.substringBeforeLast('.')
            ?.trim()
            .orEmpty()
        return base.ifBlank { "가져온 노트" }.take(MAX_TITLE_CHARS)
    }
}

data class PrepNote(
    val id: String,
    val title: String,
    val content: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
) {
    val charCount: Int get() = content.length

    fun preview(maxChars: Int = 140): String {
        val flat = content.replace(Regex("\\s+"), " ").trim()
        if (flat.length <= maxChars) return flat
        if (maxChars <= 1) return flat.take(maxChars)
        return flat.take(maxChars - 1).trimEnd() + "…"
    }
}

data class TranscriptLine(
    val id: String,
    val text: String,
    val timestampMs: Long,
)

data class Cue(
    val id: String,
    val category: CueCategory,
    val summary: String,
    val detail: String = "",
    val timestampMs: Long = 0L,
)

/** Gemini 실시간 힌트 응답 한 묶음. */
data class CueBatch(
    val topic: String = "",
    val summary: String = "",
    val cues: List<Cue> = emptyList(),
    val fallback: Boolean = false,
)

/** 기록에 저장하는 힌트 (카테고리는 id 문자열로 저장). */
data class CueRecord(
    val categoryId: String,
    val summary: String,
    val detail: String = "",
    val timestampMs: Long = 0L,
) {
    val category: CueCategory get() = CueCategory.fromRaw(categoryId) ?: CueCategory.KNOWLEDGE

    companion object {
        fun from(cue: Cue): CueRecord =
            CueRecord(categoryId = cue.category.id, summary = cue.summary, detail = cue.detail, timestampMs = cue.timestampMs)
    }
}

/** 대화 종료 자동 리캡. */
data class Recap(
    val oneLine: String = "",
    val conclusions: List<String> = emptyList(),
    val discussion: List<String> = emptyList(),
    val actionItems: List<String> = emptyList(),
    val insights: List<String> = emptyList(),
    val fallback: Boolean = false,
) {
    val isEmpty: Boolean
        get() = oneLine.isBlank() && conclusions.isEmpty() && discussion.isEmpty() &&
            actionItems.isEmpty() && insights.isEmpty()
}

data class SessionRecord(
    val id: String,
    val title: String,
    val startedAtMs: Long,
    val endedAtMs: Long,
    val prepNoteId: String? = null,
    val prepNoteTitle: String = "",
    val model: String = "",
    val transcript: List<TranscriptLine> = emptyList(),
    val cues: List<CueRecord> = emptyList(),
    val recap: Recap = Recap(),
)

/** HUD · CXR-M 전송에 쓰는 화면 상태 한 벌. */
data class HudRenderState(
    val live: Boolean = false,
    val topic: String = "",
    val summary: String = "",
    val cueCategory: String = "",
    val cueText: String = "",
    val cueDetail: String = "",
    val subtitle: String = "",
    val cueVisible: Boolean = false,
    val footer: String = "로키드 힌트",
)

enum class HudFontScale(
    val id: String,
    val label: String,
    val scale: Float,
) {
    SMALL("small", "작게", 0.82f),
    NORMAL("normal", "보통", 1.0f),
    LARGE("large", "크게", 1.25f),
    XLARGE("xlarge", "매우 크게", 1.52f),
    ;

    companion object {
        fun fromId(id: String?): HudFontScale = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

enum class SpeechLanguage(
    val id: String,
    val label: String,
    val tag: String,
) {
    KOREAN("ko", "한국어", "ko-KR"),
    ENGLISH("en", "English", "en-US"),
    ;

    companion object {
        fun fromId(id: String?): SpeechLanguage = entries.firstOrNull { it.id == id } ?: KOREAN
    }
}

enum class InputDevice(val id: String, val label: String) {
    PHONE("phone", "폰 마이크"),
    BLUETOOTH("bluetooth", "블루투스(안경)"),
    ;

    companion object {
        fun fromId(id: String?): InputDevice = entries.firstOrNull { it.id == id } ?: PHONE
    }
}

enum class AppTheme(
    val id: String,
    val label: String,
) {
    PREMIUM_DARK("premium_dark", "프리미엄 다크"),
    PASTEL_PINK_DARK("pastel_pink_dark", "파스텔 핑크 다크"),
    ;

    companion object {
        fun fromId(id: String?): AppTheme = entries.firstOrNull { it.id == id } ?: PREMIUM_DARK
    }
}
