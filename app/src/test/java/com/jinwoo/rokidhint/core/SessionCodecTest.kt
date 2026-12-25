package com.jinwoo.rokidhint.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCodecTest {

    // ---------------------------------------------------------------- 사전 노트 5,000자 제한

    @Test
    fun prepNoteLimitKeepsExactlyFiveThousandChars() {
        val exact = "가".repeat(PrepNotes.MAX_CHARS)
        assertEquals(PrepNotes.MAX_CHARS, exact.length)
        assertEquals(exact, PrepNotes.limit(exact))
        assertFalse(PrepNotes.wasTruncated(exact))
    }

    @Test
    fun prepNoteLimitTruncatesOverFiveThousand() {
        val over = "가".repeat(PrepNotes.MAX_CHARS) + "나다라"
        val limited = PrepNotes.limit(over)
        assertEquals(PrepNotes.MAX_CHARS, limited.length)
        assertEquals("가".repeat(PrepNotes.MAX_CHARS), limited)
        assertTrue(PrepNotes.wasTruncated(over))
        assertTrue(PrepNotes.wasTruncated("가".repeat(PrepNotes.MAX_CHARS + 1)))
    }

    @Test
    fun prepNoteCountLabelIsKoreanFormatted() {
        assertEquals("0 / 5,000자", PrepNotes.countLabel(""))
        assertEquals("1,234 / 5,000자", PrepNotes.countLabel("가".repeat(1234)))
        assertEquals("5,000 / 5,000자", PrepNotes.countLabel("가".repeat(6000)))
    }

    @Test
    fun prepNoteTitleCleaningAndFileTitle() {
        assertEquals("제목 없는 노트", PrepNotes.cleanTitle("   "))
        assertEquals("제목 없는 노트", PrepNotes.cleanTitle(null))
        assertEquals("가".repeat(PrepNotes.MAX_TITLE_CHARS), PrepNotes.cleanTitle("가".repeat(120)))
        assertEquals("회의 메모", PrepNotes.titleFromFileName("content/primary/회의 메모.txt"))
        assertEquals("가져온 노트", PrepNotes.titleFromFileName("   .txt"))
        assertEquals("가져온 노트", PrepNotes.titleFromFileName(null))
    }

    // ---------------------------------------------------------------- 사전 노트 직렬화

    @Test
    fun prepNoteCodecRoundTrip() {
        val notes = listOf(
            PrepNote("note_1", "오사카 여행 상담", "배경: 가족 4인\n상대: \"여행사\"\n• 예산 300만 원\n이모지 😀", 1000L, 2000L),
            PrepNote("note_2", "면접", "1분 자기소개 준비\t성과 수치", 3000L, 3500L),
        )
        val encoded = PrepNoteCodec.encode(notes)
        val decoded = PrepNoteCodec.decode(encoded)
        assertEquals(2, decoded.size)
        // 최신 수정 순 정렬
        assertEquals("note_2", decoded[0].id)
        assertEquals("note_1", decoded[1].id)
        val first = decoded[1]
        assertEquals("오사카 여행 상담", first.title)
        assertEquals("배경: 가족 4인\n상대: \"여행사\"\n• 예산 300만 원\n이모지 😀", first.content)
        assertEquals(1000L, first.createdAtMs)
        assertEquals(2000L, first.updatedAtMs)
    }

    @Test
    fun prepNoteCodecDecodeClampsOverlongLegacyContent() {
        val raw = """{"version":1,"notes":[{"id":"n1","title":"옛 노트","content":"${"가".repeat(7000)}","createdAtMs":1,"updatedAtMs":2}]}"""
        val decoded = PrepNoteCodec.decode(raw)
        assertEquals(1, decoded.size)
        assertEquals(PrepNotes.MAX_CHARS, decoded[0].content.length)
    }

    @Test
    fun prepNoteCodecDecodeHandlesCorruptAndMissingFields() {
        assertTrue(PrepNoteCodec.decode(null).isEmpty())
        assertTrue(PrepNoteCodec.decode("not json").isEmpty())
        assertTrue(PrepNoteCodec.decode("{\"notes\":\"oops\"}").isEmpty())
        val raw = """{"notes":[{"content":"내용만 있음"},"문자열",{"title":"  ","content":"본문","updatedAtMs":50}]}"""
        val decoded = PrepNoteCodec.decode(raw)
        assertEquals(2, decoded.size)
        assertEquals("제목 없는 노트", decoded.first { it.content == "내용만 있음" }.title)
        assertEquals("제목 없는 노트", decoded.first { it.updatedAtMs == 50L }.title)
        assertEquals(50L, decoded.first { it.updatedAtMs == 50L }.createdAtMs)
    }

    @Test
    fun prepNotePreviewFlattensAndTruncates() {
        val note = PrepNote("n", "제목", "첫 줄\n\n둘째 줄   셋째 줄", 0L, 0L)
        assertEquals("첫 줄 둘째 줄 셋째 줄", note.preview(50))
        assertTrue(note.preview(6).endsWith("…"))
        assertEquals(6, note.preview(6).length)
    }

    // ---------------------------------------------------------------- 세션 저장 · 요약 직렬화

    private fun sampleSession(): SessionRecord = SessionRecord(
        id = "session_1",
        title = "카페 창업 상담",
        startedAtMs = 1_700_000_000_000L,
        endedAtMs = 1_700_000_754_000L,
        prepNoteId = "note_1",
        prepNoteTitle = "카페 창업 메모",
        model = "gemini-3.8-flash",
        transcript = listOf(
            TranscriptLine("line_1", "자본금이 얼마나 필요할까요?", 1_700_000_001_000L),
            TranscriptLine("line_2", "10평이면 3,000~5,000만 원입니다.", 1_700_000_030_000L),
        ),
        cues = listOf(
            CueRecord("calculation", "초기 자본 3,000~5,000만 원", "보증금·시설·재고", 1_700_000_002_000L),
            CueRecord("action", "다음 주까지 상권 조사", "", 1_700_000_040_000L),
        ),
        recap = Recap(
            oneLine = "카페 창업 자본금과 다음 준비를 정리한 상담",
            conclusions = listOf("초기 자본 3,000~5,000만 원", "권리금 포함 여부가 관건"),
            discussion = listOf("자본금 항목 분해", "상권 조사 방법"),
            actionItems = listOf("상권 2곳 조사", "계약서 초안 검토"),
            insights = listOf("목적 달성", "다음 질문: 정책자금 자격은?"),
            fallback = false,
        ),
    )

    @Test
    fun sessionCodecRoundTripPreservesAllFields() {
        val original = sampleSession()
        val encoded = SessionCodec.encode(listOf(original))
        val decoded = SessionCodec.decode(encoded)
        assertEquals(1, decoded.size)
        val s = decoded[0]
        assertEquals(original.id, s.id)
        assertEquals(original.title, s.title)
        assertEquals(original.startedAtMs, s.startedAtMs)
        assertEquals(original.endedAtMs, s.endedAtMs)
        assertEquals("note_1", s.prepNoteId)
        assertEquals("카페 창업 메모", s.prepNoteTitle)
        assertEquals("gemini-3.8-flash", s.model)
        assertEquals(2, s.transcript.size)
        assertEquals("자본금이 얼마나 필요할까요?", s.transcript[0].text)
        assertEquals(1_700_000_030_000L, s.transcript[1].timestampMs)
        assertEquals(2, s.cues.size)
        assertEquals(CueCategory.CALCULATION, s.cues[0].category)
        assertEquals("보증금·시설·재고", s.cues[0].detail)
        assertEquals("", s.cues[1].detail)
        assertEquals(original.recap.oneLine, s.recap.oneLine)
        assertEquals(original.recap.conclusions, s.recap.conclusions)
        assertEquals(original.recap.discussion, s.recap.discussion)
        assertEquals(original.recap.actionItems, s.recap.actionItems)
        assertEquals(original.recap.insights, s.recap.insights)
        assertFalse(s.recap.fallback)
    }

    @Test
    fun sessionCodecPreservesNullPrepNoteAndFallbackFlag() {
        val session = sampleSession().copy(
            prepNoteId = null,
            prepNoteTitle = "",
            model = "샘플 시뮬레이션",
            recap = Recap(oneLine = "요약 없음", discussion = listOf("자막"), fallback = true),
        )
        val decoded = SessionCodec.decode(SessionCodec.encode(listOf(session))).single()
        assertNull(decoded.prepNoteId)
        assertEquals("", decoded.prepNoteTitle)
        assertEquals("샘플 시뮬레이션", decoded.model)
        assertTrue(decoded.recap.fallback)
        assertEquals(listOf("자막"), decoded.recap.discussion)
        assertTrue(decoded.recap.conclusions.isEmpty())
    }

    @Test
    fun sessionCodecSortsByEndedAtDescending() {
        val older = sampleSession().copy(id = "old", endedAtMs = 1000L, startedAtMs = 900L)
        val newer = sampleSession().copy(id = "new", endedAtMs = 2000L, startedAtMs = 1500L)
        val decoded = SessionCodec.decode(SessionCodec.encode(listOf(older, newer)))
        assertEquals(listOf("new", "old"), decoded.map { it.id })
    }

    @Test
    fun sessionCodecSkipsInvalidEntriesAndFixesUnknownCategory() {
        val raw = """
            {"version":1,"sessions":[
              "잘못된 항목",
              {"id":"s1","title":" ","transcript":[{"text":" "},{"text":"유효한 자막","timestampMs":5}],
               "cues":[{"categoryId":"우주정복","summary":"알 수 없는 카테고리"},{"categoryId":"fact","summary":"검증 힌트"}],
               "endedAtMs":100,"startedAtMs":50},
              {"id":"s1","title":"중복 id","endedAtMs":200}
            ]}
        """.trimIndent()
        val decoded = SessionCodec.decode(raw)
        assertEquals(1, decoded.size)
        val s = decoded[0]
        assertEquals("제목 없는 대화", s.title)
        assertEquals(1, s.transcript.size)
        assertEquals("유효한 자막", s.transcript[0].text)
        assertEquals(2, s.cues.size)
        assertEquals(CueCategory.KNOWLEDGE, s.cues[0].category)
        assertEquals(CueCategory.VERIFY, s.cues[1].category)
        assertEquals(50L, s.startedAtMs)
    }

    @Test
    fun sessionCodecDecodeHandlesCorruptInput() {
        assertTrue(SessionCodec.decode(null).isEmpty())
        assertTrue(SessionCodec.decode("null").isEmpty())
        assertTrue(SessionCodec.decode("{broken").isEmpty())
        assertTrue(SessionCodec.decode("{\"sessions\":42}").isEmpty())
    }

    @Test
    fun sessionShareTextContainsAllSections() {
        val text = SessionShareText.build(sampleSession())
        assertTrue(text.contains("로키드 힌트"))
        assertTrue(text.contains("제목: 카페 창업 상담"))
        assertTrue(text.contains("사전 노트: 카페 창업 메모"))
        assertTrue(text.contains("모델: gemini-3.8-flash"))
        assertTrue(text.contains("■ 한 줄 요약"))
        assertTrue(text.contains("카페 창업 자본금과 다음 준비를 정리한 상담"))
        assertTrue(text.contains("■ 핵심 결론"))
        assertTrue(text.contains("- 초기 자본 3,000~5,000만 원"))
        assertTrue(text.contains("■ 상세 논의"))
        assertTrue(text.contains("■ 할 일"))
        assertTrue(text.contains("- 상권 2곳 조사"))
        assertTrue(text.contains("■ 인사이트"))
        assertTrue(text.contains("■ 대화 힌트 (2개)"))
        assertTrue(text.contains("- [계산] 초기 자본 3,000~5,000만 원 — 보증금·시설·재고"))
        assertTrue(text.contains("■ 전체 자막 (2줄)"))
        assertTrue(text.contains("자본금이 얼마나 필요할까요?"))
    }

    @Test
    fun sessionShareTextHandlesEmptySections() {
        val session = sampleSession().copy(
            prepNoteTitle = "",
            model = "",
            cues = emptyList(),
            transcript = emptyList(),
            recap = Recap(oneLine = "", fallback = true),
        )
        val text = SessionShareText.build(session)
        assertTrue(text.contains("(요약 없음)"))
        assertFalse(text.contains("■ 핵심 결론"))
        assertFalse(text.contains("■ 대화 힌트"))
        assertTrue(text.contains("■ 전체 자막 (0줄)"))
    }
}
