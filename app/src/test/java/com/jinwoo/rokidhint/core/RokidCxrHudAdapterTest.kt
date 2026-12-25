package com.jinwoo.rokidhint.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RokidCxrHudAdapterTest {

    private fun state(
        cueVisible: Boolean = true,
        cueCategory: String = "지식",
        cueText: String = "프랜차이즈는 안정성, 개인 카페는 마진",
        subtitle: String = "요즘 개인 카페 창업을 생각 중인데 자본금이 얼마나 필요할까요?",
    ) = HudRenderState(
        live = true,
        topic = "카페 창업 자본금",
        summary = "10평 개인 카페 초기 자본을 묻는 중",
        cueCategory = cueCategory,
        cueText = cueText,
        cueDetail = "상세 설명",
        subtitle = subtitle,
        cueVisible = cueVisible,
        footer = "● LIVE · 로키드 힌트",
    )

    private fun walk(node: SelfViewJson): List<SelfViewJson> =
        listOf(node) + node.children.orEmpty().flatMap { walk(it) }

    @Test
    fun selfViewRootIsBlack480x640LinearLayout() {
        val adapter = RokidCxrHudAdapter()
        val root = adapter.buildSelfView(state(), HudFontScale.NORMAL)
        assertEquals("LinearLayout", root.type)
        assertEquals("root", root.props["id"])
        assertEquals("match_parent", root.props["layout_width"])
        assertEquals("match_parent", root.props["layout_height"])
        assertEquals("vertical", root.props["orientation"])
        assertEquals(HudSpec.BACKGROUND, root.props["backgroundColor"])
        assertEquals("18dp", root.props["paddingStart"])
        assertEquals("14dp", root.props["paddingBottom"])
        assertEquals("480×640", "${HudSpec.SCREEN_WIDTH}×${HudSpec.SCREEN_HEIGHT}")
    }

    @Test
    fun selfViewHasExpectedNodeTree() {
        val root = RokidCxrHudAdapter().buildSelfView(state())
        val ids = root.children.orEmpty().map { it.id }
        assertEquals(listOf("topic", "summary", "cueCard", "subtitle", "footer"), ids)
        val cueCard = root.children!!.first { it.id == "cueCard" }
        assertEquals("LinearLayout", cueCard.type)
        assertEquals(listOf("cueBadge", "cueText"), cueCard.children.orEmpty().map { it.id })
        assertEquals("TextView", cueCard.children!!.first().type)
    }

    @Test
    fun allNodeIdsAreUniqueAndMatchCxrPattern() {
        val root = RokidCxrHudAdapter().buildSelfView(state())
        val nodes = walk(root)
        val ids = nodes.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        for (id in ids) {
            assertTrue("잘못된 id: $id", Regex("[a-zA-Z0-9_]+").matches(id))
            assertTrue(id.length <= CxrHudLimits.MAX_UPDATE_ID_CHARS)
        }
    }

    @Test
    fun textViewsCarryRequiredPropsWithExplicitUnits() {
        val root = RokidCxrHudAdapter().buildSelfView(state())
        for (node in walk(root).filter { it.type == "TextView" }) {
            assertEquals("match_parent", node.props["layout_width"])
            assertNotNull("${node.id} layout_height", node.props["layout_height"])
            assertNotNull("${node.id} text", node.props["text"])
            assertTrue(node.props["text"] is String)
            val size = node.props["textSize"] as String
            assertTrue("${node.id} textSize=$size", size.endsWith("sp"))
            val color = node.props["textColor"] as String
            assertTrue("${node.id} textColor=$color", color.startsWith("#"))
        }
    }

    @Test
    fun paletteIsBlackBackgroundGreenText() {
        val root = RokidCxrHudAdapter().buildSelfView(state())
        val nodes = walk(root)
        assertEquals("#FF000000", root.props["backgroundColor"])
        val topic = nodes.first { it.id == "topic" }
        assertEquals("#FF00FF66", topic.props["textColor"])
        assertEquals("bold", topic.props["textStyle"])
        val cueCard = nodes.first { it.id == "cueCard" }
        assertEquals("#2200FF66", cueCard.props["backgroundColor"])
        val footer = nodes.first { it.id == "footer" }
        assertTrue((footer.props["textColor"] as String).endsWith("00FF66"))
    }

    @Test
    fun visibleCueShowsBadgeAndText() {
        val root = RokidCxrHudAdapter().buildSelfView(state(cueVisible = true))
        val nodes = walk(root)
        val badge = nodes.first { it.id == "cueBadge" }
        val cueText = nodes.first { it.id == "cueText" }
        assertEquals("지식 · 힌트", badge.props["text"])
        assertEquals("프랜차이즈는 안정성, 개인 카페는 마진", cueText.props["text"])
    }

    @Test
    fun hiddenCueClearsTextAndMakesCardTransparent() {
        val root = RokidCxrHudAdapter().buildSelfView(state(cueVisible = false, cueText = "숨겨야 할 힌트"))
        val nodes = walk(root)
        assertEquals("", nodes.first { it.id == "cueBadge" }.props["text"])
        assertEquals("", nodes.first { it.id == "cueText" }.props["text"])
        assertEquals("#00000000", nodes.first { it.id == "cueCard" }.props["backgroundColor"])
    }

    @Test
    fun cueVisibleFalseWhenCueTextBlank() {
        val sanitized = RokidCxrHudAdapter().sanitize(state(cueVisible = true, cueText = "   "))
        assertFalse(sanitized.cueVisible)
    }

    @Test
    fun fontScaleChangesAllTextSizes() {
        val adapter = RokidCxrHudAdapter()
        val normal = adapter.textSizes(HudFontScale.NORMAL)
        val small = adapter.textSizes(HudFontScale.SMALL)
        val large = adapter.textSizes(HudFontScale.LARGE)
        val xlarge = adapter.textSizes(HudFontScale.XLARGE)
        assertEquals("20sp", normal["topic"])
        assertEquals("19sp", normal["cueText"])
        assertEquals("16sp", normal["subtitle"])
        assertTrue(spValue(small["cueText"]!!) < spValue(normal["cueText"]!!))
        assertTrue(spValue(large["cueText"]!!) > spValue(normal["cueText"]!!))
        assertTrue(spValue(xlarge["cueText"]!!) > spValue(large["cueText"]!!))

        val rootX = adapter.buildSelfView(state(), HudFontScale.XLARGE)
        val cueX = walk(rootX).first { it.id == "cueText" }
        assertEquals("${(19f * HudFontScale.XLARGE.scale).toInt()}sp", cueX.props["textSize"])
    }

    private fun spValue(text: String): Int = text.removeSuffix("sp").toInt()

    @Test
    fun clampsEveryTextFieldToHudLimits() {
        val longState = HudRenderState(
            live = true,
            topic = "가".repeat(200),
            summary = "나".repeat(200),
            cueCategory = "다".repeat(60),
            cueText = "라".repeat(400),
            subtitle = "마".repeat(500),
            cueVisible = true,
            footer = "바".repeat(100),
        )
        val s = RokidCxrHudAdapter().sanitize(longState)
        assertEquals(CxrHudLimits.MAX_TOPIC_CHARS, s.topic.length)
        assertEquals(CxrHudLimits.MAX_SUMMARY_CHARS, s.summary.length)
        assertEquals(CxrHudLimits.MAX_CUE_BADGE_CHARS, s.cueCategory.length)
        assertEquals(CxrHudLimits.MAX_CUE_TEXT_CHARS, s.cueText.length)
        assertEquals(CxrHudLimits.MAX_SUBTITLE_CHARS, s.subtitle.length)
        assertEquals(CxrHudLimits.MAX_FOOTER_CHARS, s.footer.length)
        assertTrue(s.cueText.endsWith("…"))

        val json = RokidCxrHudAdapter().buildSelfViewJson(longState)
        assertTrue(json.contains("…"))
        assertFalse(json.contains("가".repeat(CxrHudLimits.MAX_TOPIC_CHARS + 1)))
    }

    @Test
    fun clampsNewlinesToSingleLineFields() {
        val s = RokidCxrHudAdapter().sanitize(state(cueText = "첫 줄\n둘째 줄\n셋째 줄"))
        assertEquals("첫 줄 둘째 줄 셋째 줄", s.cueText)
        assertFalse(RokidCxrHudAdapter().buildSelfViewJson(state(cueText = "첫 줄\n둘째 줄")).contains("\\n"))
    }

    @Test
    fun buildUpdateFromNullContainsAllTargetNodes() {
        val adapter = RokidCxrHudAdapter()
        val update = adapter.buildUpdate(null, state())
        val ids = update.updateList.map { it.id }
        assertTrue(ids.containsAll(listOf("topic", "summary", "cueCard", "cueBadge", "cueText", "subtitle", "footer")))
        assertTrue(ids.all { Regex("[a-zA-Z0-9_]+").matches(it) })
    }

    @Test
    fun buildUpdateEmitsOnlyChangedFields() {
        val adapter = RokidCxrHudAdapter()
        val prev = state()
        assertTrue(adapter.buildUpdate(prev, state()).isEmpty)

        val next = prev.copy(cueText = "새 힌트 요약", subtitle = "새 자막")
        val update = adapter.buildUpdate(prev, next)
        val ids = update.updateList.map { it.id }
        assertEquals(setOf("cueText", "subtitle"), ids.toSet())
        val cueUpdate = update.updateList.first { it.id == "cueText" }
        assertEquals(mapOf("text" to "새 힌트 요약"), cueUpdate.props)
    }

    @Test
    fun buildUpdateJsonIsCxrActionUpdateArray() {
        val adapter = RokidCxrHudAdapter()
        val prev = state()
        val next = prev.copy(topic = "새 주제", cueVisible = false)
        val json = adapter.buildUpdateJson(prev, next)
        @Suppress("UNCHECKED_CAST")
        val parsed = MiniJson.parse(json) as List<Any?>
        assertTrue(parsed.isNotEmpty())
        for (item in parsed) {
            @Suppress("UNCHECKED_CAST")
            val map = item as Map<String, Any?>
            assertEquals("update", map["action"])
            val id = map["id"] as String
            assertTrue(Regex("[a-zA-Z0-9_]+").matches(id))
            assertTrue(map["props"] is Map<*, *>)
        }
        val topicUpdate = parsed.map { it as Map<*, *> }.first { it["id"] == "topic" }
        @Suppress("UNCHECKED_CAST")
        val props = topicUpdate["props"] as Map<String, Any?>
        assertEquals("새 주제", props["text"])

        val cardUpdate = parsed.map { it as Map<*, *> }.first { it["id"] == "cueCard" }
        @Suppress("UNCHECKED_CAST")
        val cardProps = cardUpdate["props"] as Map<String, Any?>
        assertEquals("#00000000", cardProps["backgroundColor"])
    }

    @Test
    fun buildUpdateWhenCueReappearsRestoresTextAndCard() {
        val adapter = RokidCxrHudAdapter()
        val hidden = state(cueVisible = false)
        val shown = state(cueVisible = true, cueText = "다시 뜬 힌트")
        val update = adapter.buildUpdate(hidden, shown)
        val ids = update.updateList.map { it.id }.toSet()
        assertEquals(setOf("cueCard", "cueBadge", "cueText"), ids)
        assertEquals("다시 뜬 힌트", update.updateList.first { it.id == "cueText" }.props["text"])
        assertEquals("#2200FF66", update.updateList.first { it.id == "cueCard" }.props["backgroundColor"])
    }

    @Test
    fun selfViewSerializesToParseableJson() {
        val json = RokidCxrHudAdapter().buildSelfViewJson(state())
        val parsed = MiniJson.parseOrNull(json) as? Map<*, *>
        assertNotNull(parsed)
        assertEquals("LinearLayout", parsed!!["type"])
        assertEquals("root", (parsed["props"] as Map<*, *>)["id"])
        val children = parsed["children"] as List<*>
        assertEquals(5, children.size)
    }

    // ---------------------------------------------------------------- 연결 상태 정직성

    private class FakeBridge(
        var sdk: Boolean = true,
        var glasses: Boolean = true,
        var openResult: Boolean = true,
        var updateResult: Boolean = true,
    ) : CxrBridge {
        val opened = ArrayList<String>()
        val updated = ArrayList<String>()
        var closed = 0
        override fun isSdkAvailable(): Boolean = sdk
        override fun isGlassesConnected(): Boolean = glasses
        override fun openCustomView(viewJson: String): Boolean {
            opened.add(viewJson)
            return openResult
        }
        override fun updateCustomView(updateJson: String): Boolean {
            updated.add(updateJson)
            return updateResult
        }
        override fun closeCustomView(): Boolean {
            closed += 1
            return true
        }
    }

    private val fullConfig = CxrAuthConfig(snLcPresent = true, snLcName = "sn.lc", clientSecret = "secret-1234567890")

    @Test
    fun statusNotConfiguredNeverClaimsConnectedEvenWithConnectedBridge() {
        val bridge = FakeBridge()
        val adapter = RokidCxrHudAdapter(bridge)
        val status = adapter.status(CxrAuthConfig())
        assertEquals(CxrConnectionState.NOT_CONFIGURED, status.state)
        assertFalse(status.connected)
        assertEquals("미연결 · 폰/HUD 미리보기 모드", status.label)
        assertTrue(status.detail.contains("sn.lc"))
        assertTrue(status.detail.contains("CLIENT_SECRET"))

        val result = adapter.openHud(CxrAuthConfig(), state())
        assertFalse(result.ok)
        assertTrue(result.message.contains("미연결"))
        assertTrue(bridge.opened.isEmpty())
    }

    @Test
    fun statusConfiguredWithoutSdkIsNotConnected() {
        val adapterNoBridge = RokidCxrHudAdapter(null)
        val status = adapterNoBridge.status(fullConfig)
        assertEquals(CxrConnectionState.SDK_MISSING, status.state)
        assertFalse(status.connected)
        assertTrue(status.label.startsWith("미연결"))
        assertTrue(status.detail.contains("CXR-M SDK"))

        val bridgeNotIncluded = FakeBridge(sdk = false)
        val adapter = RokidCxrHudAdapter(bridgeNotIncluded)
        val status2 = adapter.status(fullConfig)
        assertEquals(CxrConnectionState.SDK_MISSING, status2.state)
        assertFalse(adapter.openHud(fullConfig, state()).ok)
        assertTrue(bridgeNotIncluded.opened.isEmpty())
    }

    @Test
    fun statusConfiguredSdkButGlassesDisconnectedIsNotConnected() {
        val bridge = FakeBridge(glasses = false)
        val adapter = RokidCxrHudAdapter(bridge)
        val status = adapter.status(fullConfig)
        assertEquals(CxrConnectionState.GLASSES_NOT_CONNECTED, status.state)
        assertFalse(status.connected)
        assertTrue(status.label.startsWith("미연결"))
        val result = adapter.openHud(fullConfig, state())
        assertFalse(result.ok)
        assertTrue(result.message.contains("미연결"))
        assertTrue(bridge.opened.isEmpty())
    }

    @Test
    fun statusConnectedOnlyWhenAllReady() {
        val adapter = RokidCxrHudAdapter(FakeBridge())
        val status = adapter.status(fullConfig)
        assertEquals(CxrConnectionState.CONNECTED, status.state)
        assertTrue(status.connected)
        assertEquals("연결됨 · CXR-M HUD 전송 중", status.label)
        assertTrue(status.sdkIncluded)
    }

    @Test
    fun configRequiresBothSnLcAndClientSecret() {
        assertFalse(CxrAuthConfig(snLcPresent = false, clientSecret = "abc").isConfigured())
        assertFalse(CxrAuthConfig(snLcPresent = true, clientSecret = " ").isConfigured())
        assertTrue(CxrAuthConfig(snLcPresent = true, clientSecret = "abc").isConfigured())
        val adapter = RokidCxrHudAdapter(FakeBridge())
        assertEquals(CxrConnectionState.NOT_CONFIGURED, adapter.status(CxrAuthConfig(snLcPresent = true, clientSecret = "")).state)
        assertTrue(adapter.status(CxrAuthConfig(snLcPresent = true, clientSecret = "")).detail.contains("CLIENT_SECRET"))
        assertFalse(adapter.status(CxrAuthConfig(snLcPresent = false, clientSecret = "abc")).detail.contains("CLIENT_SECRET"))
    }

    @Test
    fun secretIsMaskedInConfig() {
        val config = CxrAuthConfig(snLcPresent = true, clientSecret = "secret-1234567890")
        val masked = config.maskedSecret
        assertFalse(masked == config.clientSecret)
        assertTrue(masked.contains("•"))
        assertTrue(masked.startsWith("secr"))
        assertTrue(masked.endsWith("7890"))
    }

    @Test
    fun openUpdateCloseCallsBridgeWhenConnected() {
        val bridge = FakeBridge()
        val adapter = RokidCxrHudAdapter(bridge)
        val opened = adapter.openHud(fullConfig, state())
        assertTrue(opened.ok)
        assertTrue(adapter.isHudOpen)
        assertEquals(1, bridge.opened.size)
        assertEquals(opened.payload, bridge.opened.first())
        assertTrue(bridge.opened.first().contains("\"cueCard\""))

        val prev = state()
        val next = prev.copy(cueText = "갱신된 힌트")
        val updated = adapter.updateHud(fullConfig, prev, next)
        assertTrue(updated.ok)
        assertEquals(1, bridge.updated.size)
        assertTrue(updated.payload.contains("\"action\":\"update\""))
        assertTrue(updated.payload.contains("갱신된 힌트"))

        val status = adapter.closeHud(fullConfig)
        assertTrue(status.connected)
        assertEquals(1, bridge.closed)
        assertFalse(adapter.isHudOpen)
    }

    @Test
    fun openFailureIsReportedAsNotConnected() {
        val bridge = FakeBridge(openResult = false)
        val adapter = RokidCxrHudAdapter(bridge)
        val result = adapter.openHud(fullConfig, state())
        assertFalse(result.ok)
        assertEquals(CxrConnectionState.ERROR, result.status.state)
        assertFalse(result.ok && result.status.connected)
        assertFalse(adapter.isHudOpen)
        assertTrue(result.message.contains("미연결"))
    }

    @Test
    fun updateWhenNotConnectedDoesNotCallBridge() {
        val bridge = FakeBridge(glasses = false)
        val adapter = RokidCxrHudAdapter(bridge)
        val result = adapter.updateHud(fullConfig, null, state())
        assertFalse(result.ok)
        assertTrue(bridge.updated.isEmpty())
    }

    @Test
    fun unavailableBridgeNeverReportsConnected() {
        val adapter = RokidCxrHudAdapter(UnavailableCxrBridge(sdkPresent = true))
        val status = adapter.status(fullConfig)
        assertFalse(status.connected)
        assertEquals(CxrConnectionState.GLASSES_NOT_CONNECTED, status.state)
        assertTrue(status.label.contains("미연결"))
    }

    @Test
    fun integrationNotesMentionAarAndSnLc() {
        assertTrue(CxrSdkIntegration.EXPECTED_ARTIFACT.contains("com.rokid.cxr:client-m"))
        assertTrue(CxrSdkIntegration.INTEGRATION_NOTES.contains("client-m"))
        assertTrue(CxrSdkIntegration.INTEGRATION_NOTES.contains("sn.lc"))
        assertTrue(CxrSdkIntegration.INTEGRATION_NOTES.contains("CLIENT_SECRET"))
        assertTrue(CxrSdkIntegration.INTEGRATION_NOTES.contains("CxrBridge"))
    }
}
