package com.jinwoo.rokidhint.core

/**
 * Gemini 가 돌려준 실시간 힌트/리캡 JSON 을 안전하게 읽는다.
 *
 * - Gemini 는 가끔 ```json 코드 블록이나 앞뒤 설명을 붙여 준다 → [extractJson] 로 벗겨 낸다.
 * - 7대 카테고리([CueCategory]) 라벨·영문 id·별칭을 모두 받는다.
 * - JSON 이 아니거나 망가졌으면 원문을 지식 힌트 하나로 폴백한다. (절대 예외를 밖으로 던지지 않는다)
 */
object CueParser {
    const val MAX_CUES = 4
    const val MAX_SUMMARY_CHARS = 90
    const val MAX_DETAIL_CHARS = 400
    const val MAX_TOPIC_CHARS = 40
    const val MAX_RECAP_ONE_LINE = 240
    const val MAX_RECAP_ITEMS = 8
    const val MAX_RECAP_ITEM_CHARS = 280

    private const val FALLBACK_SUMMARY = "힌트를 읽지 못했어요. 다시 시도해 주세요."

    // ------------------------------------------------------------------ Cues

    fun parse(
        raw: String?,
        enabled: Set<CueCategory> = CueCategory.entries.toSet(),
        nowMs: Long = 0L,
        idPrefix: String = "cue",
    ): CueBatch {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) {
            return fallbackBatch("", enabled, nowMs, idPrefix)
        }
        val parsed = extractJson(clean)?.let { MiniJson.parseOrNull(it) }
        if (parsed == null) {
            return fallbackBatch(clean, enabled, nowMs, idPrefix)
        }

        var topic = ""
        var summary = ""
        var rawCueItems: List<Any?> = emptyList()
        when (parsed) {
            is Map<*, *> -> {
                topic = firstNonBlank(parsed, "topic", "title", "currentTopic", "current_topic")
                summary = firstNonBlank(parsed, "summary", "aiSummary", "ai_summary", "overview")
                rawCueItems = (parsed.jsonArray("cues")
                    ?: parsed.jsonArray("hints")
                    ?: parsed.jsonArray("items")).orEmpty()
                if (rawCueItems.isEmpty() && hasAnyKey(parsed, "category", "summary", "text", "hint")) {
                    rawCueItems = listOf(parsed)
                }
            }
            is List<*> -> rawCueItems = parsed
            else -> return fallbackBatch(clean, enabled, nowMs, idPrefix)
        }

        val parsedCues = ArrayList<Cue>()
        var cursor = 0
        for (item in rawCueItems) {
            val map = item as? Map<*, *> ?: continue
            val category = CueCategory.fromRaw(
                firstNonBlank(map, "category", "type", "label", "kind")
            ) ?: continue
            val cueSummary = firstNonBlank(map, "summary", "text", "hint", "content", "title")
            if (cueSummary.isBlank()) continue
            val cueDetail = firstNonBlank(map, "detail", "details", "description", "explanation", "more")
            cursor += 1
            parsedCues.add(
                Cue(
                    id = "${idPrefix}_$cursor",
                    category = category,
                    summary = clampText(cueSummary, MAX_SUMMARY_CHARS),
                    detail = clampText(cueDetail, MAX_DETAIL_CHARS),
                    timestampMs = nowMs,
                )
            )
        }

        val filtered = parsedCues
            .filter { it.category in enabled }
            .distinctBy { it.category to it.summary.lowercase() }
            .take(MAX_CUES)
            .mapIndexed { index, cue -> cue.copy(id = "${idPrefix}_${index + 1}") }

        val safeTopic = clampText(topic.ifBlank { "현재 대화" }, MAX_TOPIC_CHARS)
        val safeSummary = clampText(summary, 120)

        // JSON 은 읽혔는데 켜 둔 카테고리에 해당하는 힌트가 없는 경우 → 폴백 문구를 넣지 않고 빈 결과.
        if (filtered.isEmpty() && parsedCues.isNotEmpty()) {
            return CueBatch(topic = safeTopic, summary = safeSummary, cues = emptyList(), fallback = false)
        }
        if (filtered.isEmpty()) {
            return fallbackBatch(clean, enabled, nowMs, idPrefix, topic = safeTopic, summary = safeSummary)
        }
        return CueBatch(topic = safeTopic, summary = safeSummary, cues = filtered, fallback = false)
    }

    private fun fallbackBatch(
        source: String,
        enabled: Set<CueCategory>,
        nowMs: Long,
        idPrefix: String,
        topic: String = "현재 대화",
        summary: String = "",
    ): CueBatch {
        if (enabled.isEmpty()) {
            return CueBatch(topic = topic, summary = summary, cues = emptyList(), fallback = true)
        }
        val category = when {
            CueCategory.KNOWLEDGE in enabled -> CueCategory.KNOWLEDGE
            else -> enabled.first()
        }
        val body = source.trim()
        val cue = if (body.isEmpty()) {
            Cue(
                id = "${idPrefix}_1",
                category = category,
                summary = FALLBACK_SUMMARY,
                detail = "Gemini 응답이 비어 있었어요. 잠시 뒤 다시 시도해 주세요.",
                timestampMs = nowMs,
            )
        } else {
            val flat = flatten(body)
            Cue(
                id = "${idPrefix}_1",
                category = category,
                summary = clampText(flat, MAX_SUMMARY_CHARS),
                detail = clampText(body, MAX_DETAIL_CHARS),
                timestampMs = nowMs,
            )
        }
        return CueBatch(topic = topic, summary = summary, cues = listOf(cue), fallback = true)
    }

    // ------------------------------------------------------------------ Recap

    fun parseRecap(
        raw: String?,
        fallbackSource: List<String> = emptyList(),
    ): Recap {
        val clean = raw?.trim().orEmpty()
        val parsed = if (clean.isEmpty()) null else extractJson(clean)?.let { MiniJson.parseOrNull(it) }
        val map = parsed as? Map<*, *>
        if (map != null) {
            val oneLine = firstNonBlank(map, "oneLine", "one_line", "summary", "title", "overview")
            val conclusions = stringList(map["conclusions"] ?: map["keyConclusions"] ?: map["key_conclusions"] ?: map["keys"])
            val discussion = stringList(map["discussion"] ?: map["detailedDiscussion"] ?: map["discussionDetails"] ?: map["details"])
            val actions = stringList(map["actionItems"] ?: map["action_items"] ?: map["todos"] ?: map["actions"])
            val insights = stringList(map["insights"] ?: map["insight"] ?: map["nextQuestions"] ?: map["next_questions"] ?: map["notes"])
            val recap = Recap(
                oneLine = clampText(oneLine, MAX_RECAP_ONE_LINE),
                conclusions = conclusions,
                discussion = discussion,
                actionItems = actions,
                insights = insights,
                fallback = false,
            )
            if (!recap.isEmpty) return recap
            // JSON 은 읽혔는데 쓸 내용이 없는 경우 → 원문 "{}" 을 평문으로 쓰지 않고 자막으로 폴백.
            return fallbackRecap(fallbackSource)
        }

        // JSON 이 아니면 평문을 그대로 읽는다.
        val bullets = clean
            .lineSequence()
            .map { it.trim().trimStart('-', '*', '•', '·').trim() }
            .filter { it.isNotEmpty() }
            .map { clampText(it, MAX_RECAP_ITEM_CHARS) }
            .take(MAX_RECAP_ITEMS)
            .toList()
        if (bullets.isNotEmpty()) {
            return Recap(
                oneLine = clampText(bullets.first(), MAX_RECAP_ONE_LINE),
                discussion = bullets.drop(1).ifEmpty { bullets },
                fallback = true,
            )
        }

        return fallbackRecap(fallbackSource)
    }

    /** API 키가 없거나 리캡 호출이 실패했을 때: 자막을 버리지 않고 그대로 기록한다. */
    fun fallbackRecap(lines: List<String>, reason: String = ""): Recap {
        val bullets = lines
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .takeLast(MAX_RECAP_ITEMS)
            .map { clampText(it, MAX_RECAP_ITEM_CHARS) }
        val head = bullets.firstOrNull().orEmpty()
        val oneLine = if (head.isNotEmpty()) {
            "자동 요약 없이 저장됨 · " + clampText(head, 160)
        } else {
            reason.ifBlank { "자동 요약을 만들지 못했어요. 자막은 그대로 저장했어요." }
        }
        val notes = buildList {
            add("자동 리캡을 만들지 못해 대화 자막을 그대로 정리했어요.")
            if (reason.isNotBlank()) add(reason)
            add("설정에서 Gemini API 키를 등록하면 다음 대화부터 요약이 자동으로 만들어져요.")
        }
        return Recap(
            oneLine = clampText(oneLine, MAX_RECAP_ONE_LINE),
            discussion = bullets,
            insights = notes,
            fallback = true,
        )
    }

    // ------------------------------------------------------------------ helpers

    /** 코드 펜스·앞뒤 설명을 걷어 내고 첫 JSON 객체/배열만 꺼낸다. */
    fun extractJson(raw: String): String? {
        var text = raw.trim()
        val fence = Regex("```(?:json|JSON)?\\s*([\\s\\S]*?)```").find(text)
        if (fence != null) {
            text = fence.groupValues[1].trim()
        }
        val objStart = text.indexOf('{')
        val arrStart = text.indexOf('[')
        val start: Int
        val open: Char
        val close: Char
        when {
            objStart >= 0 && (arrStart < 0 || objStart < arrStart) -> {
                start = objStart; open = '{'; close = '}'
            }
            arrStart >= 0 -> {
                start = arrStart; open = '['; close = ']'
            }
            else -> return null
        }
        val end = text.lastIndexOf(close)
        if (end <= start) return null
        // 괄호 짝을 세어 중간에 끊긴 첫 조각을 살린다.
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
                continue
            }
            when (c) {
                '"' -> inString = true
                open -> depth += 1
                close -> {
                    depth -= 1
                    if (depth == 0) return text.substring(start, i + 1)
                }
            }
        }
        return text.substring(start, end + 1)
    }

    fun clampText(text: String, max: Int): String {
        val flat = flatten(text)
        if (flat.length <= max) return flat
        if (max <= 1) return flat.take(max)
        return flat.take(max - 1).trimEnd() + "…"
    }

    fun flatten(text: String): String = text.replace(Regex("\\s+"), " ").trim()

    private fun firstNonBlank(map: Map<*, *>, vararg keys: String): String {
        for (key in keys) {
            val v = map[key]
            val s = when (v) {
                is String -> v.trim()
                is Number, is Boolean -> v.toString()
                else -> ""
            }
            if (s.isNotEmpty()) return s
        }
        return ""
    }

    private fun hasAnyKey(map: Map<*, *>, vararg keys: String): Boolean =
        keys.any { map.containsKey(it) }

    private fun stringList(value: Any?): List<String> {
        val out = ArrayList<String>()
        when (value) {
            is String -> {
                value.lineSequence().forEach { line ->
                    val cleaned = line.trim().trimStart('-', '*', '•', '·').trim()
                    if (cleaned.isNotEmpty()) out.add(clampText(cleaned, MAX_RECAP_ITEM_CHARS))
                }
            }
            is Iterable<*> -> {
                for (item in value) {
                    val s = when (item) {
                        is String -> item
                        is Map<*, *> -> firstNonBlank(item, "text", "content", "item", "summary", "title", "question")
                        is Number, is Boolean -> item.toString()
                        else -> ""
                    }.trim()
                    if (s.isNotEmpty()) out.add(clampText(s, MAX_RECAP_ITEM_CHARS))
                }
            }
            is Map<*, *> -> {
                for ((_, v) in value) {
                    val s = v?.toString()?.trim().orEmpty()
                    if (s.isNotEmpty()) out.add(clampText(s, MAX_RECAP_ITEM_CHARS))
                }
            }
            else -> Unit
        }
        return out.distinct().take(MAX_RECAP_ITEMS)
    }
}
