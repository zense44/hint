package com.jinwoo.rokidhint.core

/**
 * API 키 없이도 앱 전체를 바로 체험할 수 있는 '샘플 대화 시뮬레이션'.
 * 카페 창업 상담 대화를 한 줄씩 흘려보내며 7대 카테고리 힌트를 차례로 띄운다.
 */
object SampleSimulation {

    const val PREP_TITLE = "샘플 · 카페 창업 상담"

    val prepContent: String = """
        상대: 예비 창업 상담사 (소상공인센터)
        내 입장: 퇴근 후 개인 카페 창업을 준비 중, 예산 3,000~4,000만 원
        핵심 질문:
        1) 10평 개인 카페 초기 자본금은 얼마나 필요할까?
        2) 프랜차이즈와 개인 카페 중 무엇이 나을까?
        3) 임대료 월 200만 원은 적정한가?
        참고: 보증금·권리금·시설비를 나눠서 물어보기
    """.trimIndent()

    data class SampleTurn(
        val line: String,
        val topic: String,
        val aiSummary: String,
        val category: CueCategory,
        val cueSummary: String,
        val cueDetail: String,
    )

    val turns: List<SampleTurn> = listOf(
        SampleTurn(
            line = "요즘 개인 카페 창업을 생각 중인데, 10평 정도면 자본금이 얼마나 필요할까요?",
            topic = "카페 창업 자본금",
            aiSummary = "10평 개인 카페 초기 자본 규모를 묻는 중",
            category = CueCategory.CALCULATION,
            cueSummary = "10평 개인 카페 초기 자본은 보통 3,000~5,000만 원",
            cueDetail = "보증금·시설 공사·집기·초도 재고·운전자금(3개월분)으로 나눠 보세요. 임대 조건과 지역에 따라 차이가 크니 ① 보증금 ② 권리금 ③ 시설비 순서로 확인하면 정확해집니다.",
        ),
        SampleTurn(
            line = "프랜차이즈가 나을까요, 개인 카페가 나을까요?",
            topic = "프랜차이즈 vs 개인 카페",
            aiSummary = "브랜드 방식 선택의 장단점 비교 중",
            category = CueCategory.KNOWLEDGE,
            cueSummary = "프랜차이즈=안정성·브랜드, 개인=마진·자유도",
            cueDetail = "프랜차이즈는 레시피·마케팅·공급망이 준비된 대신 가맹비·로열티가 있고, 개인 카페는 원가율과 메뉴를 직접 정할 수 있지만 상권·메뉴를 스스로 검증해야 합니다.",
        ),
        SampleTurn(
            line = "프랜차이즈 로열티가 5% 정도라고 하던데 맞나요?",
            topic = "프랜차이즈 로열티",
            aiSummary = "로열티 5% 수치의 사실 여부를 확인하는 중",
            category = CueCategory.VERIFY,
            cueSummary = "로열티 5%는 평균치 · 브랜드별로 달라 계약서 확인 필요",
            cueDetail = "5%는 흔한 수준이지만 브랜드마다 다르고, 로열티 외에 가맹비·물류 마진·광고 분담금이 붙을 수 있습니다. '총 가맹비용'을 계약서에서 확인해 보세요.",
        ),
        SampleTurn(
            line = "어떻게 물어보면 임대 조건을 정확히 알 수 있을까요?",
            topic = "임대 조건 확인법",
            aiSummary = "임대 계약에서 확인할 항목을 정리하는 중",
            category = CueCategory.EXPRESSION,
            cueSummary = "이렇게 물어보세요: \"보증금·권리금·월세·관리비를 각각 얼마인가요?\"",
            cueDetail = "답변 예시: \"보증금과 권리금을 따로 알려주시고, 관리비에 수도·가스·냉난방이 포함되는지도 확인하고 싶습니다. 계약 기간과 갱신 조건도 함께 알려주세요.\"",
        ),
        SampleTurn(
            line = "이 골목은 유동인구가 많다는데, 배후 상권은 어떤지 모르겠어요.",
            topic = "상권과 유동인구",
            aiSummary = "유동인구와 배후 상권을 함께 봐야 하는 상황",
            category = CueCategory.UNDERSTAND,
            cueSummary = "유동인구보다 '체류 시간·배후 세대·경쟁 카페 수'가 중요",
            cueDetail = "지나가는 사람이 많아도 오래 머물지 않으면 카페 매출로 이어지기 어렵습니다. ① 배후 주거·직장 인구 ② 점심/저녁 유동 ③ 반경 300m 경쟁 카페 수를 함께 보세요.",
        ),
        SampleTurn(
            line = "아까 3,000만 원 예산이라고 했는데, 그 예산으로 가능할까요?",
            topic = "예산 3,000만 원 점검",
            aiSummary = "앞서 말한 3,000만 원 예산과 견적을 대조하는 중",
            category = CueCategory.MEMORY,
            cueSummary = "앞서 말씀하신 예산 3,000만 원 기준으로 다시 비교",
            cueDetail = "보증금 1,000만 원 + 시설·집기 1,500만 원 + 재고·운전자금 500만 원이면 예산에 맞지만, 권리금이 붙으면 3,000만 원을 넘길 수 있습니다. 권리금 포함 총액으로 다시 계산해 보세요.",
        ),
        SampleTurn(
            line = "그럼 다음 주까지 뭘 준비해 가면 좋을까요?",
            topic = "다음 주 준비 사항",
            aiSummary = "다음 주까지 해 둘 일을 정리하는 중",
            category = CueCategory.ACTION,
            cueSummary = "다음 주까지: 후보 상권 2곳 유동인구 조사 + 계약서 초안 검토",
            cueDetail = "① 후보 상권 2곳을 평일·주말 점심/저녁에 각각 방문해 유동인구와 경쟁 카페 기록 ② 임대 계약서 초안을 받아 특약·갱신 조건 확인 ③ 소상공인 정책자금 자격 조회.",
        ),
        SampleTurn(
            line = "월 매출이 1,500만 원이면 손익분기점은 어느 정도일까요?",
            topic = "손익분기점(BEP)",
            aiSummary = "월 매출 1,500만 원 기준 수익 구조를 계산하는 중",
            category = CueCategory.CALCULATION,
            cueSummary = "원가율 35%·임대 200만·인건비 250만이면 BEP 약 1,150만 원",
            cueDetail = "가정: 재료 원가율 35%, 월세·관리비 200만 원, 인건비 250만 원, 기타 100만 원. 고정비 550만 원 ÷ 공헌이익률 65% ≈ 846만 원이 기본 BEP이고, 대표 인건비를 넣으면 약 1,150만 원입니다. 단위: 원/월.",
        ),
    )

    private val topics = listOf(
        "카페 창업 자본금",
        "프랜차이즈 vs 개인 카페",
        "프랜차이즈 로열티",
        "임대 조건 확인법",
        "상권과 유동인구",
        "예산 3,000만 원 점검",
        "다음 주 준비 사항",
        "손익분기점(BEP)",
    )

    fun turnAt(step: Int): SampleTurn = turns[step.coerceAtLeast(0) % turns.size]

    /** step 번째 대사를 기준으로 힌트 한 묶음을 만든다. */
    fun batchForStep(
        step: Int,
        nowMs: Long = 0L,
        idPrefix: String = "sample",
        enabled: Set<CueCategory> = CueCategory.entries.toSet(),
    ): CueBatch {
        val t = turnAt(step)
        val cue = Cue(
            id = "${idPrefix}_${step + 1}",
            category = t.category,
            summary = t.cueSummary,
            detail = t.cueDetail,
            timestampMs = nowMs,
        )
        if (enabled.isNotEmpty() && t.category !in enabled) {
            return CueBatch(topic = t.topic, summary = t.aiSummary, cues = emptyList(), fallback = false)
        }
        if (enabled.isEmpty()) {
            return CueBatch(topic = t.topic, summary = t.aiSummary, cues = emptyList(), fallback = false)
        }
        return CueBatch(topic = t.topic, summary = t.aiSummary, cues = listOf(cue), fallback = false)
    }

    val recap: Recap = Recap(
        oneLine = "개인 카페 창업 자본금·프랜차이즈 비교·임대 조건·손익분기점까지 점검한 상담",
        conclusions = listOf(
            "10평 개인 카페 초기 자본은 3,000~5,000만 원, 예산 3,000만 원이면 권리금 포함 여부가 관건",
            "프랜차이즈는 안정성, 개인 카페는 마진과 자유도가 장점",
            "로열티 5%는 평균치일 뿐 브랜드별 계약서 확인이 필요",
            "월 매출 1,500만 원이면 대표 인건비 포함 손익분기점은 약 1,150만 원",
        ),
        discussion = listOf(
            "예산 범위와 10평 기준 초기 자본 항목(보증금·시설·집기·재고·운전자금)을 나눠 확인함",
            "프랜차이즈와 개인 카페의 장단점, 로열티 외 숨은 비용을 비교함",
            "임대 조건을 보증금·권리금·월세·관리비로 나눠 묻는 표현을 정리함",
            "유동인구보다 체류 시간·배후 인구·경쟁 카페 수가 중요하다는 점을 확인함",
            "다음 주 준비 사항과 손익분기점 계산 가정을 정리함",
        ),
        actionItems = listOf(
            "다음 주까지 후보 상권 2곳 유동인구·경쟁 카페 조사",
            "임대 계약서 초안의 보증금·권리금·관리비·갱신 조건 확인",
            "소상공인 정책자금 자격 조회",
        ),
        insights = listOf(
            "대화 목적 달성: 자본금·브랜드 선택·임대 조건·손익분기점까지 질문이 모두 다뤄짐",
            "다음 질문 제안: 예상 월 매출과 원가율은 얼마로 잡아야 할까요?",
            "다음 질문 제안: 권리금을 포함하면 총 창업비는 얼마인가요?",
            "다음 질문 제안: 소상공인 창업 지원금이나 정책자금을 받을 수 있을까요?",
        ),
        fallback = false,
    )

    fun topicForStep(step: Int): String = topics[step.coerceAtLeast(0) % topics.size]
}
