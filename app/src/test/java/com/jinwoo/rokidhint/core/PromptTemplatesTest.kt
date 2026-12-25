package com.jinwoo.rokidhint.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptTemplatesTest {

    @Test
    fun liveCueSystemPromptListsAllSevenCategoriesAndJsonSchema() {
        val prompt = PromptTemplates.liveCueSystemPrompt(CueCategory.entries.toSet())
        CueCategory.entries.forEach { category ->
            assertTrue("누락: ${category.label}", prompt.contains("${category.label}(${category.id})"))
            assertTrue(prompt.contains(category.description))
        }
        assertTrue(prompt.contains("{\"topic\""))
        assertTrue(prompt.contains("\"cues\""))
        assertTrue(prompt.contains("\"category\""))
        assertTrue(prompt.contains("\"detail\""))
        assertTrue(prompt.contains("사전 노트"))
    }

    @Test
    fun liveCueSystemPromptMarksDisabledCategories() {
        val prompt = PromptTemplates.liveCueSystemPrompt(setOf(CueCategory.KNOWLEDGE, CueCategory.ACTION))
        assertTrue(prompt.contains("지식(knowledge): 개념 설명 [켜짐]"))
        assertTrue(prompt.contains("검증(verify): 팩트체크 [꺼짐]"))
        assertTrue(prompt.contains("[지금 켜져 있는 카테고리]\n지식(knowledge), 실행(action)"))
    }

    @Test
    fun liveCueSystemPromptFallsBackToAllWhenEnabledEmpty() {
        val prompt = PromptTemplates.liveCueSystemPrompt(emptySet())
        assertTrue(prompt.contains("지식(knowledge), 표현(expression)"))
        assertTrue(prompt.contains("실행(action)"))
    }

    @Test
    fun liveCueUserPromptIncludesPrepNoteTranscriptAndRecentCues() {
        val note = PrepNote("n1", "카페 창업 메모", "상대: 상담사\n내 입장: 예비 창업자", 0L, 0L)
        val lines = listOf(
            TranscriptLine("l1", "자본금이 얼마나 필요할까요?", 1_000L),
            TranscriptLine("l2", "10평이면 3,000만 원 정도입니다.", 5_000L),
        )
        val recent = listOf(Cue("c1", CueCategory.CALCULATION, "초기 자본 3,000~5,000만 원", "", 1L))
        val prompt = PromptTemplates.liveCueUserPrompt(note, lines, recent, "ko-KR")
        assertTrue(prompt.contains("[사전 노트 — 참고 배경 정보]"))
        assertTrue(prompt.contains("제목: 카페 창업 메모"))
        assertTrue(prompt.contains("상대: 상담사"))
        assertTrue(prompt.contains("[이미 보여 준 힌트 — 반복 금지]"))
        assertTrue(prompt.contains("- [계산] 초기 자본 3,000~5,000만 원"))
        assertTrue(prompt.contains("[자막 언어] ko-KR"))
        assertTrue(prompt.contains("자본금이 얼마나 필요할까요?"))
        assertTrue(prompt.contains("10평이면 3,000만 원 정도입니다."))
        assertTrue(prompt.contains("( ${Formatters.timeWithSeconds(1_000L)} )"))
    }

    @Test
    fun liveCueUserPromptHandlesNoPrepAndNoTranscript() {
        val prompt = PromptTemplates.liveCueUserPrompt(null, emptyList(), emptyList())
        assertFalse(prompt.contains("[사전 노트"))
        assertFalse(prompt.contains("[이미 보여 준 힌트"))
        assertTrue(prompt.contains("아직 자막이 없습니다"))
        assertTrue(prompt.contains("사전 노트를 참고해"))
    }

    @Test
    fun liveCueUserPromptIncludesExtraInstruction() {
        val prompt = PromptTemplates.liveCueUserPrompt(null, emptyList(), emptyList(), extraInstruction = "표현 위주로")
        assertTrue(prompt.contains("[추가 지시] 표현 위주로"))
    }

    @Test
    fun recapSystemPromptRequiresRecapFields() {
        val prompt = PromptTemplates.recapSystemPrompt()
        listOf("oneLine", "conclusions", "discussion", "actionItems", "insights").forEach {
            assertTrue("누락: $it", prompt.contains("\"$it\""))
        }
        assertTrue(prompt.contains("마크다운 코드 블록 금지"))
        assertTrue(prompt.contains("지어내지 마세요"))
    }

    @Test
    fun recapUserPromptIncludesPrepNoteCuesAndTranscript() {
        val note = PrepNote("n1", "면접 메모", "지원 직무: 백엔드", 0L, 0L)
        val lines = listOf(TranscriptLine("l1", "자기소개를 시작해 주세요.", 2_000L))
        val cues = listOf(Cue("c1", CueCategory.EXPRESSION, "성과 수치를 넣으세요", "", 1L))
        val prompt = PromptTemplates.recapUserPrompt(note, lines, cues, "en-US")
        assertTrue(prompt.contains("[사전 노트 — 대화 전 메모]"))
        assertTrue(prompt.contains("지원 직무: 백엔드"))
        assertTrue(prompt.contains("[대화 중 띄운 힌트 목록]"))
        assertTrue(prompt.contains("- [표현] 성과 수치를 넣으세요"))
        assertTrue(prompt.contains("[자막 언어] en-US"))
        assertTrue(prompt.contains("자기소개를 시작해 주세요."))
        assertTrue(prompt.contains("리캡 JSON 으로만 정리하세요"))
    }

    @Test
    fun transcriptTextKeepsTailWithinMaxChars() {
        val lines = (1..50).map { i ->
            TranscriptLine("l$i", "대화 줄 $i " + "가".repeat(40), i * 1000L)
        }
        val text = PromptTemplates.transcriptText(lines, 500)
        assertTrue(text.length <= 500)
        assertTrue(text.contains("대화 줄 50"))
        assertFalse(text.contains("대화 줄 1 "))
        // 줄 순서는 시간순 유지
        val idx20 = text.indexOf("대화 줄 20")
        val idx50 = text.indexOf("대화 줄 50")
        if (idx20 >= 0) assertTrue(idx20 < idx50)
    }

    @Test
    fun transcriptTextReturnsEmptyForNoLines() {
        assertEquals("", PromptTemplates.transcriptText(emptyList(), 100))
    }

    @Test
    fun sampleSimulationCoversAllSevenCategories() {
        val categories = SampleSimulation.turns.map { it.category }.toSet()
        assertEquals(CueCategory.entries.toSet(), categories)
        assertEquals(CueCategory.entries.size, 8 - 1) // 8개 대사에 7개 카테고리(계산 중복)
        assertTrue(SampleSimulation.prepContent.length <= PrepNotes.MAX_CHARS)
        assertTrue(SampleSimulation.recap.conclusions.isNotEmpty())
        assertTrue(SampleSimulation.recap.actionItems.isNotEmpty())
        assertTrue(SampleSimulation.recap.insights.any { it.contains("목적 달성") })
        assertTrue(SampleSimulation.recap.insights.any { it.contains("다음 질문") })
    }

    @Test
    fun sampleBatchRespectsEnabledCategories() {
        val first = SampleSimulation.turnAt(0)
        val enabled = SampleSimulation.batchForStep(0, 123L, "sample", setOf(first.category))
        assertEquals(1, enabled.cues.size)
        assertEquals(first.category, enabled.cues[0].category)
        assertEquals(123L, enabled.cues[0].timestampMs)

        val disabled = SampleSimulation.batchForStep(0, 123L, "sample", setOf(CueCategory.ACTION))
        if (first.category != CueCategory.ACTION) {
            assertTrue(disabled.cues.isEmpty())
            assertEquals(first.topic, disabled.topic)
        }
        val none = SampleSimulation.batchForStep(0, 123L, "sample", emptySet())
        assertTrue(none.cues.isEmpty())
    }

    @Test
    fun sampleStepWrapsAround() {
        assertEquals(SampleSimulation.turnAt(0), SampleSimulation.turnAt(SampleSimulation.turns.size))
        assertEquals(SampleSimulation.turnAt(1), SampleSimulation.turnAt(SampleSimulation.turns.size + 1))
        assertEquals(SampleSimulation.turnAt(0), SampleSimulation.turnAt(-3))
    }

    @Test
    fun defaultSessionTitleUsesPrepTitleOrShortDate() {
        val fixed = 1_700_000_000_000L
        assertEquals("카페 창업 메모", Formatters.defaultSessionTitle(fixed, "카페 창업 메모"))
        assertTrue(Formatters.defaultSessionTitle(fixed, null).startsWith("대화 "))
        assertTrue(Formatters.defaultSessionTitle(fixed, "  ").startsWith("대화 "))
        assertEquals(60, Formatters.defaultSessionTitle(fixed, "가".repeat(100)).length)
    }

    @Test
    fun formattersDuration() {
        assertEquals("0초", Formatters.duration(500L))
        assertEquals("45초", Formatters.duration(45_000L))
        assertEquals("2분", Formatters.duration(120_000L))
        assertEquals("2분 5초", Formatters.duration(125_000L))
        assertEquals("0초", Formatters.duration(-500L))
    }
}
