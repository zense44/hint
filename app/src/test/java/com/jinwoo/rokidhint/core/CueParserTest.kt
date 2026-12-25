package com.jinwoo.rokidhint.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CueParserTest {

    @Test
    fun parseAllSevenCategoriesKoreanLabels() {
        val raw = """
            {
              "topic": "카페 창업 상담",
              "summary": "자본금과 브랜드 선택을 상의하는 중",
              "cues": [
                {"category":"지식","summary":"프랜차이즈는 안정성, 개인은 마진","detail":"상세1"},
                {"category":"표현","summary":"보증금·권리금을 나눠 물어보세요","detail":"상세2"},
                {"category":"검증","summary":"로열티 5%는 평균치 — 계약서 확인","detail":"상세3"},
                {"category":"이해","summary":"체류 시간과 배후 인구가 중요","detail":"상세4"},
                {"category":"기억","summary":"앞서 말한 예산 3,000만 원 기준","detail":"상세5"},
                {"category":"계산","summary":"BEP 약 1,150만 원","detail":"상세6"},
                {"category":"실행","summary":"다음 주까지 상권 조사","detail":"상세7"}
              ]
            }
        """.trimIndent()
        // MAX_CUES(4) 를 확인하기 위해 카테고리별로 하나씩 따로 파싱한다.
        for (category in CueCategory.entries) {
            val single = """
                {"topic":"주제","summary":"요약","cues":[{"category":"${category.label}","summary":"${category.label} 힌트","detail":"설명"}]}
            """.trimIndent()
            val batch = CueParser.parse(single, CueCategory.entries.toSet(), 1234L)
            assertFalse(batch.fallback)
            assertEquals(1, batch.cues.size)
            assertEquals(category, batch.cues[0].category)
            assertEquals("${category.label} 힌트", batch.cues[0].summary)
            assertEquals("설명", batch.cues[0].detail)
            assertEquals(1234L, batch.cues[0].timestampMs)
        }
        // 전체를 한 번에 넣으면 상위 4개까지만.
        val all = CueParser.parse(raw, CueCategory.entries.toSet(), 10L)
        assertEquals(4, all.cues.size)
        assertEquals("카페 창업 상담", all.topic)
        assertEquals("자본금과 브랜드 선택을 상의하는 중", all.summary)
        assertEquals(CueCategory.KNOWLEDGE, all.cues[0].category)
    }

    @Test
    fun parseEnglishIdsAndAliases() {
        val raw = """
            {"cues":[
              {"category":"fact_check","summary":"검증 힌트"},
              {"category":"reply","summary":"표현 힌트"},
              {"category":"concept","summary":"지식 힌트"},
              {"category":"background","summary":"이해 힌트"},
              {"category":"recall","summary":"기억 힌트"},
              {"category":"math","summary":"계산 힌트"},
              {"category":"action_item","summary":"실행 힌트"}
            ]}
        """.trimIndent()
        val expected = listOf(
            CueCategory.VERIFY, CueCategory.EXPRESSION, CueCategory.KNOWLEDGE, CueCategory.UNDERSTAND,
            CueCategory.MEMORY, CueCategory.CALCULATION, CueCategory.ACTION,
        )
        expected.forEachIndexed { index, category ->
            val item = """{"category":"${listOf("fact_check", "reply", "concept", "background", "recall", "math", "action_item")[index]}","summary":"힌트$index"}"""
            val batch = CueParser.parse("""{"cues":[$item]}""", CueCategory.entries.toSet(), 1L)
            assertEquals(category, batch.cues.first().category)
        }
        assertNotNull(CueParser.parse(raw, CueCategory.entries.toSet(), 1L).cues.firstOrNull())
    }

    @Test
    fun fromRawHandlesUppercaseAndSuffixes() {
        assertEquals(CueCategory.KNOWLEDGE, CueCategory.fromRaw("KNOWLEDGE"))
        assertEquals(CueCategory.VERIFY, CueCategory.fromRaw("검증(팩트체크)"))
        assertEquals(CueCategory.ACTION, CueCategory.fromRaw(" action item "))
        assertEquals(null, CueCategory.fromRaw(""))
        assertEquals(null, CueCategory.fromRaw(null))
    }

    @Test
    fun parseStripsCodeFenceAndSurroundingProse() {
        val raw = """
            아래는 힌트입니다.
            ```json
            {"topic":"면접","summary":"자기소개 준비 중","cues":[{"category":"표현","summary":"1분 자기소개에는 성과 수치를 넣으세요","detail":"예시 포함"}]}
            ```
            도움이 되셨나요?
        """.trimIndent()
        val batch = CueParser.parse(raw, CueCategory.entries.toSet(), 77L)
        assertFalse(batch.fallback)
        assertEquals("면접", batch.topic)
        assertEquals(CueCategory.EXPRESSION, batch.cues[0].category)
        assertEquals("1분 자기소개에는 성과 수치를 넣으세요", batch.cues[0].summary)
    }

    @Test
    fun parseFiltersDisabledCategories() {
        val raw = """
            {"topic":"주제","summary":"요약","cues":[
              {"category":"지식","summary":"지식 힌트"},
              {"category":"검증","summary":"검증 힌트"},
              {"category":"실행","summary":"실행 힌트"}
            ]}
        """.trimIndent()
        val enabled = setOf(CueCategory.KNOWLEDGE, CueCategory.ACTION)
        val batch = CueParser.parse(raw, enabled, 5L)
        assertFalse(batch.fallback)
        assertEquals(listOf(CueCategory.KNOWLEDGE, CueCategory.ACTION), batch.cues.map { it.category })
        assertEquals(listOf("지식 힌트", "실행 힌트"), batch.cues.map { it.summary })
    }

    @Test
    fun parseAllCategoriesDisabledReturnsEmptyWithoutFallback() {
        val raw = """{"topic":"주제","cues":[{"category":"지식","summary":"지식 힌트"}]}"""
        val batch = CueParser.parse(raw, emptySet(), 5L)
        assertTrue(batch.cues.isEmpty())
        assertFalse(batch.fallback)
        assertEquals("주제", batch.topic)
    }

    @Test
    fun parseKeepsAtMostFourCues() {
        val items = (1..7).joinToString(",") { i ->
            """{"category":"${CueCategory.entries[i % 7].label}","summary":"힌트$i"}"""
        }
        val batch = CueParser.parse("""{"cues":[$items]}""", CueCategory.entries.toSet(), 1L)
        assertEquals(CueParser.MAX_CUES, batch.cues.size)
    }

    @Test
    fun parseClampsLongFieldsAndCollapsesWhitespace() {
        val longSummary = "가".repeat(300)
        val longDetail = "나".repeat(900)
        val longTopic = "다".repeat(120)
        val raw = """{"topic":"$longTopic","summary":"라\n마","cues":[{"category":"지식","summary":"$longSummary","detail":"$longDetail"}]}"""
        val batch = CueParser.parse(raw, CueCategory.entries.toSet(), 1L)
        assertEquals(CueParser.MAX_TOPIC_CHARS, batch.topic.length)
        assertTrue(batch.topic.endsWith("…"))
        assertEquals("라 마", batch.summary)
        assertEquals(CueParser.MAX_SUMMARY_CHARS, batch.cues[0].summary.length)
        assertTrue(batch.cues[0].summary.endsWith("…"))
        assertEquals(CueParser.MAX_DETAIL_CHARS, batch.cues[0].detail.length)
    }

    @Test
    fun parsePlainTextFallsBackToKnowledgeCue() {
        val raw = "  보증금과 권리금을 따로 물어보세요.  "
        val batch = CueParser.parse(raw, CueCategory.entries.toSet(), 9L)
        assertTrue(batch.fallback)
        assertEquals(1, batch.cues.size)
        assertEquals(CueCategory.KNOWLEDGE, batch.cues[0].category)
        assertEquals("보증금과 권리금을 따로 물어보세요.", batch.cues[0].summary)
        assertEquals(9L, batch.cues[0].timestampMs)
    }

    @Test
    fun parseFallbackUsesFirstEnabledCategoryWhenKnowledgeDisabled() {
        val enabled = setOf(CueCategory.ACTION, CueCategory.VERIFY)
        val batch = CueParser.parse("평문 힌트", enabled, 1L)
        assertTrue(batch.fallback)
        assertTrue(batch.cues.first().category in enabled)
    }

    @Test
    fun parseEmptyOrNullGivesGuidanceFallback() {
        val fromNull = CueParser.parse(null, CueCategory.entries.toSet(), 1L)
        assertTrue(fromNull.fallback)
        assertEquals(1, fromNull.cues.size)
        assertTrue(fromNull.cues[0].summary.contains("힌트를 읽지 못했어요"))

        val fromBlank = CueParser.parse("   ", CueCategory.entries.toSet(), 1L)
        assertTrue(fromBlank.fallback)
        assertEquals(1, fromBlank.cues.size)
    }

    @Test
    fun parseInvalidJsonFallsBackToRawSummary() {
        val raw = "{cues: this is not json"
        val batch = CueParser.parse(raw, CueCategory.entries.toSet(), 1L)
        assertTrue(batch.fallback)
        assertEquals(1, batch.cues.size)
        assertTrue(batch.cues[0].detail.contains("this is not json"))
    }

    @Test
    fun parseArrayRootAndSingleCueObject() {
        val arr = """[{"category":"계산","summary":"예산의 35%는 재료비"},{"category":"실행","summary":"견적 3곳 비교"}]"""
        val batch = CueParser.parse(arr, CueCategory.entries.toSet(), 1L)
        assertEquals(2, batch.cues.size)
        assertEquals(CueCategory.CALCULATION, batch.cues[0].category)

        val single = """{"category":"이해","summary":"상대방은 소상공인센터 상담사","detail":"배경"}"""
        val singleBatch = CueParser.parse(single, CueCategory.entries.toSet(), 1L)
        assertEquals(1, singleBatch.cues.size)
        assertEquals(CueCategory.UNDERSTAND, singleBatch.cues[0].category)
    }

    @Test
    fun parseSkipsUnknownOrSummarylessCuesAndDeduplicates() {
        val raw = """
            {"cues":[
              {"category":"우주정복","summary":"알 수 없는 카테고리"},
              {"category":"지식","summary":""},
              {"category":"지식","summary":"중복 힌트","detail":"A"},
              {"category":"지식","summary":"중복 힌트","detail":"B"},
              {"category":"계산","summary":"단위를 붙이세요"}
            ]}
        """.trimIndent()
        val batch = CueParser.parse(raw, CueCategory.entries.toSet(), 1L)
        assertFalse(batch.fallback)
        assertEquals(listOf("중복 힌트", "단위를 붙이세요"), batch.cues.map { it.summary })
    }

    @Test
    fun parseRecapValidJson() {
        val raw = """
            ```json
            {
              "oneLine": "카페 창업 자본금과 손익분기점을 정리한 상담",
              "conclusions": ["초기 자본 3,000~5,000만 원", "BEP 약 1,150만 원"],
              "discussion": ["자본금 항목 분해", "권리금 포함 재계산"],
              "actionItems": ["상권 조사", "계약서 검토"],
              "insights": ["목적 달성: 자본·임대·BEP 정리", "다음 질문: 정책자금 자격은?"]
            }
            ```
        """.trimIndent()
        val recap = CueParser.parseRecap(raw)
        assertFalse(recap.fallback)
        assertEquals("카페 창업 자본금과 손익분기점을 정리한 상담", recap.oneLine)
        assertEquals(2, recap.conclusions.size)
        assertEquals(2, recap.discussion.size)
        assertEquals(listOf("상권 조사", "계약서 검토"), recap.actionItems)
        assertEquals(2, recap.insights.size)
    }

    @Test
    fun parseRecapAcceptsStringAndObjectItems() {
        val raw = """
            {
              "one_line": "한 줄 요약",
              "conclusions": "- 결론 A\n- 결론 B",
              "discussion": [{"text":"논의 1"},{"content":"논의 2"}],
              "actionItems": "할 일 하나",
              "insights": ["인사이트"]
            }
        """.trimIndent()
        val recap = CueParser.parseRecap(raw)
        assertEquals("한 줄 요약", recap.oneLine)
        assertEquals(listOf("결론 A", "결론 B"), recap.conclusions)
        assertEquals(listOf("논의 1", "논의 2"), recap.discussion)
        assertEquals(listOf("할 일 하나"), recap.actionItems)
        assertEquals(listOf("인사이트"), recap.insights)
    }

    @Test
    fun parseRecapPlainTextBecomesBullets() {
        val recap = CueParser.parseRecap("첫 줄 요약\n- 둘째 논의\n- 셋째 논의")
        assertTrue(recap.fallback)
        assertEquals("첫 줄 요약", recap.oneLine)
        assertEquals(listOf("둘째 논의", "셋째 논의"), recap.discussion)
    }

    @Test
    fun parseRecapEmptyOrInvalidFallsBackToTranscript() {
        val fromEmpty = CueParser.parseRecap("", listOf("대화 첫 줄", "대화 둘째 줄"))
        assertTrue(fromEmpty.fallback)
        assertTrue(fromEmpty.oneLine.contains("대화 첫 줄"))
        assertEquals(listOf("대화 첫 줄", "대화 둘째 줄"), fromEmpty.discussion)

        val fromInvalid = CueParser.parseRecap("{}", listOf("자막 A"))
        assertTrue(fromInvalid.fallback)
        assertEquals(listOf("자막 A"), fromInvalid.discussion)
    }

    @Test
    fun fallbackRecapIncludesReasonAndTranscript() {
        val recap = CueParser.fallbackRecap(listOf("첫 줄", "둘째 줄"), "HTTP 429 사용 한도")
        assertTrue(recap.fallback)
        assertTrue(recap.oneLine.contains("첫 줄"))
        assertEquals(listOf("첫 줄", "둘째 줄"), recap.discussion)
        assertTrue(recap.insights.any { it.contains("HTTP 429") })
        assertTrue(recap.insights.any { it.contains("Gemini API 키") })
    }

    @Test
    fun parseRecapFallbackIsNonEmptyWhenNoLines() {
        val recap = CueParser.fallbackRecap(emptyList())
        assertTrue(recap.fallback)
        assertNotNull(recap.oneLine)
        assertTrue(recap.oneLine.isNotBlank())
        assertTrue(recap.isEmpty.not())
    }

    @Test
    fun extractJsonSalvagesBalancedObjectFromProse() {
        val extracted = CueParser.extractJson("설명 {\"a\":\"b {c}\",\"d\":[1,2]} 꼬리")
        assertEquals("{\"a\":\"b {c}\",\"d\":[1,2]}", extracted)
        assertEquals(null, CueParser.extractJson("no json here"))
    }

    @Test
    fun clampTextAndFlatten() {
        assertEquals("a b c", CueParser.flatten("  a\n b\tc  "))
        assertEquals("가나…", CueParser.clampText("가나다라마", 3))
        assertEquals("가나다라마", CueParser.clampText("가나다라마", 10))
    }
}
