package com.jinwoo.rokidhint.core

/**
 * 사전 노트 · 대화 세션(리캡 포함) 로컬 JSON 직렬화/역직렬화.
 * 파일 저장은 data/PrepNoteStore.kt · data/SessionStore.kt 가 하고, 형식은 여기서 순수 Kotlin 으로 고정한다.
 */
object PrepNoteCodec {
    private const val VERSION = 1

    fun encode(notes: List<PrepNote>): String {
        val root = linkedMapOf<String, Any?>(
            "version" to VERSION,
            "notes" to notes.map { encodeNote(it) },
        )
        return MiniJson.stringify(root)
    }

    fun encodeNote(note: PrepNote): Map<String, Any?> = linkedMapOf(
        "id" to note.id,
        "title" to note.title,
        "content" to note.content,
        "createdAtMs" to note.createdAtMs,
        "updatedAtMs" to note.updatedAtMs,
    )

    /** 망가진 파일이어도 예외 없이 빈 목록/읽을 수 있는 항목만 돌려준다. */
    fun decode(raw: String?): List<PrepNote> {
        if (raw.isNullOrBlank()) return emptyList()
        val root = MiniJson.parseOrNull(raw) ?: return emptyList()
        val items: List<*> = when (root) {
            is Map<*, *> -> root.jsonArray("notes").orEmpty()
            is List<*> -> root
            else -> return emptyList()
        }
        val out = ArrayList<PrepNote>()
        for (item in items) {
            val map = item as? Map<*, *> ?: continue
            val id = map.jsonString("id").trim().ifBlank { Ids.newId("note") }
            val title = PrepNotes.cleanTitle(map.jsonString("title"))
            val content = PrepNotes.limit(map.jsonString("content"))
            val updated = map.jsonLong("updatedAtMs", 0L).takeIf { it > 0L } ?: System.currentTimeMillis()
            val created = map.jsonLong("createdAtMs", updated).takeIf { it > 0L } ?: updated
            out.add(PrepNote(id, title, content, created, updated))
        }
        return out.distinctBy { it.id }.sortedByDescending { it.updatedAtMs }
    }
}

object SessionCodec {
    private const val VERSION = 1

    fun encode(sessions: List<SessionRecord>): String {
        val root = linkedMapOf<String, Any?>(
            "version" to VERSION,
            "sessions" to sessions.sortedByDescending { it.endedAtMs }.map { encodeSession(it) },
        )
        return MiniJson.stringify(root)
    }

    fun encodeSession(s: SessionRecord): Map<String, Any?> = linkedMapOf(
        "id" to s.id,
        "title" to s.title,
        "startedAtMs" to s.startedAtMs,
        "endedAtMs" to s.endedAtMs,
        "prepNoteId" to s.prepNoteId,
        "prepNoteTitle" to s.prepNoteTitle,
        "model" to s.model,
        "transcript" to s.transcript.map { line ->
            linkedMapOf<String, Any?>(
                "id" to line.id,
                "text" to line.text,
                "timestampMs" to line.timestampMs,
            )
        },
        "cues" to s.cues.map { cue ->
            linkedMapOf<String, Any?>(
                "categoryId" to cue.categoryId,
                "summary" to cue.summary,
                "detail" to cue.detail,
                "timestampMs" to cue.timestampMs,
            )
        },
        "recap" to linkedMapOf<String, Any?>(
            "oneLine" to s.recap.oneLine,
            "conclusions" to s.recap.conclusions,
            "discussion" to s.recap.discussion,
            "actionItems" to s.recap.actionItems,
            "insights" to s.recap.insights,
            "fallback" to s.recap.fallback,
        ),
    )

    fun decode(raw: String?): List<SessionRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        val root = MiniJson.parseOrNull(raw) ?: return emptyList()
        val items: List<*> = when (root) {
            is Map<*, *> -> root.jsonArray("sessions").orEmpty()
            is List<*> -> root
            else -> return emptyList()
        }
        val out = ArrayList<SessionRecord>()
        for (item in items) {
            val map = item as? Map<*, *> ?: continue
            val id = map.jsonString("id").trim().ifBlank { Ids.newId("session") }
            val ended = map.jsonLong("endedAtMs", 0L).takeIf { it > 0L } ?: System.currentTimeMillis()
            val started = map.jsonLong("startedAtMs", ended).takeIf { it > 0L } ?: ended
            val transcript = map.jsonArray("transcript").orEmpty().mapIndexedNotNull { idx, rawLine ->
                val lm = rawLine as? Map<*, *> ?: return@mapIndexedNotNull null
                val text = lm.jsonString("text").trim()
                if (text.isEmpty()) return@mapIndexedNotNull null
                TranscriptLine(
                    id = lm.jsonString("id").ifBlank { "line_$idx" },
                    text = text,
                    timestampMs = lm.jsonLong("timestampMs", started),
                )
            }
            val cues = map.jsonArray("cues").orEmpty().mapNotNull { rawCue ->
                val cm = rawCue as? Map<*, *> ?: return@mapNotNull null
                val summary = cm.jsonString("summary").trim()
                if (summary.isEmpty()) return@mapNotNull null
                val category = CueCategory.fromRaw(cm.jsonString("categoryId")) ?: CueCategory.KNOWLEDGE
                CueRecord(
                    categoryId = category.id,
                    summary = summary,
                    detail = cm.jsonString("detail"),
                    timestampMs = cm.jsonLong("timestampMs", started),
                )
            }
            val rm = map.jsonObject("recap")
            val recap = if (rm == null) {
                Recap()
            } else {
                Recap(
                    oneLine = rm.jsonString("oneLine"),
                    conclusions = rm.jsonStringList("conclusions"),
                    discussion = rm.jsonStringList("discussion"),
                    actionItems = rm.jsonStringList("actionItems"),
                    insights = rm.jsonStringList("insights"),
                    fallback = rm.jsonBool("fallback"),
                )
            }
            out.add(
                SessionRecord(
                    id = id,
                    title = map.jsonString("title").trim().ifBlank { "제목 없는 대화" },
                    startedAtMs = started,
                    endedAtMs = ended,
                    prepNoteId = map.jsonString("prepNoteId").trim().ifBlank { null },
                    prepNoteTitle = map.jsonString("prepNoteTitle"),
                    model = map.jsonString("model"),
                    transcript = transcript,
                    cues = cues,
                    recap = recap,
                )
            )
        }
        return out.distinctBy { it.id }.sortedByDescending { it.endedAtMs }
    }

    private fun Map<*, *>.jsonStringList(key: String): List<String> =
        jsonArray(key).orEmpty().mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } }
}

/** 기록 상세 화면의 공유(ACTION_SEND) 본문. */
object SessionShareText {

    fun build(session: SessionRecord): String = buildString {
        appendLine("🕶️ 로키드 힌트 · ${Formatters.dateTime(session.endedAtMs)}")
        appendLine("제목: ${session.title}")
        if (session.prepNoteTitle.isNotBlank()) {
            appendLine("사전 노트: ${session.prepNoteTitle}")
        }
        val mins = Formatters.duration(session.endedAtMs - session.startedAtMs)
        appendLine("진행: $mins · 자막 ${session.transcript.size}줄 · 힌트 ${session.cues.size}개")
        if (session.model.isNotBlank()) appendLine("모델: ${session.model}")
        appendLine()

        appendLine("■ 한 줄 요약")
        appendLine(session.recap.oneLine.ifBlank { "(요약 없음)" })
        appendLine()

        appendSection("핵심 결론", session.recap.conclusions)
        appendSection("상세 논의", session.recap.discussion)
        appendSection("할 일", session.recap.actionItems)
        appendSection("인사이트", session.recap.insights)

        if (session.cues.isNotEmpty()) {
            appendLine("■ 대화 힌트 (${session.cues.size}개)")
            session.cues.forEach { cue ->
                append("- [${cue.category.label}] ${cue.summary}")
                if (cue.detail.isNotBlank()) append(" — ${cue.detail}")
                appendLine()
            }
            appendLine()
        }

        appendLine("■ 전체 자막 (${session.transcript.size}줄)")
        session.transcript.forEach { line ->
            appendLine("( ${Formatters.timeWithSeconds(line.timestampMs)} ) ${line.text}")
        }
    }.trim()

    private fun StringBuilder.appendSection(title: String, items: List<String>) {
        if (items.isEmpty()) return
        appendLine("■ $title")
        items.forEach { appendLine("- $it") }
        appendLine()
    }
}
