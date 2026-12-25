package com.jinwoo.rokidhint.core

/**
 * Rokid CXR-M SDK 커스텀 뷰(Custom View) 프로토콜과 호환되는 HUD 어댑터.
 *
 * 공식 SDK(`com.rokid.cxr:client-m`)의 `SelfViewJson` / `UpdateViewJson` 구조를 그대로 옮겨
 * 순수 Kotlin 으로 JSON 을 만든다. SDK 바이너리는 인증/사설 Maven 접근이 필요할 수 있어
 * 이 프로젝트에는 기본 포함하지 않았고, 실제 연결 지점은 [CxrBridge] 와 [CxrSdkIntegration] 주석에 정리했다.
 *
 * CXR-M 커스텀 뷰 JSON (2025~2026 공개 샘플 기준)
 * - open  : `{"type":"LinearLayout","props":{...},"children":[...]}`
 *           지원 type: LinearLayout / RelativeLayout / TextView / ImageView
 * - update: `[{"action":"update","id":"topic","props":{"text":"..."}}]`
 * - 색상은 안경에서 초록 채널 위주로 렌더링된다. 배경 #000000 · 포인트 #00FF66.
 *
 * 정직한 상태 원칙: sn.lc 와 CLIENT_SECRET 이 모두 없거나, CXR-M SDK/안경 연결이 없으면
 * 절대 "연결됨"으로 표시하지 않는다. 모두 `미연결 · 폰/HUD 미리보기 모드` 로만 보여 준다.
 */

// ------------------------------------------------------------------ SDK 와 같은 모양의 JSON 모델

data class SelfViewJson(
    val type: String,
    val props: LinkedHashMap<String, Any?>,
    val children: List<SelfViewJson>? = null,
) {
    val id: String get() = props["id"] as? String ?: ""

    fun toMap(): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        map["type"] = type
        map["props"] = props
        if (children != null) map["children"] = children.map { it.toMap() }
        return map
    }

    fun toJson(): String = MiniJson.stringify(toMap())
}

data class UpdateJson(
    val id: String,
    val props: Map<String, Any?>,
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "action" to "update",
        "id" to id,
        "props" to props,
    )
}

data class UpdateViewJson(
    val updateList: List<UpdateJson>,
) {
    fun toMap(): List<Map<String, Any?>> = updateList.map { it.toMap() }
    fun toJson(): String = MiniJson.stringify(toMap())
    val isEmpty: Boolean get() = updateList.isEmpty()
}

/** HUD 글자 수 제한 — 480×640 마이크로 LED 에서 잘리지 않는 길이. */
object CxrHudLimits {
    const val MAX_TOPIC_CHARS = 40
    const val MAX_SUMMARY_CHARS = 72
    const val MAX_CUE_BADGE_CHARS = 22
    const val MAX_CUE_TEXT_CHARS = 110
    const val MAX_SUBTITLE_CHARS = 120
    const val MAX_FOOTER_CHARS = 28
    const val MAX_UPDATE_ID_CHARS = 24
}

// ------------------------------------------------------------------ 연결 상태 · 인증

enum class CxrConnectionState(val label: String) {
    NOT_CONFIGURED("미연결 · 폰/HUD 미리보기 모드"),
    SDK_MISSING("미연결 · 폰/HUD 미리보기 모드"),
    GLASSES_NOT_CONNECTED("미연결 · 폰/HUD 미리보기 모드"),
    ERROR("미연결 · 폰/HUD 미리보기 모드"),
    CONNECTED("연결됨 · CXR-M HUD 전송 중"),
    ;

    val isConnected: Boolean get() = this == CONNECTED
}

data class CxrAuthConfig(
    val snLcPresent: Boolean = false,
    val snLcName: String = "",
    val clientSecret: String = "",
    val deviceMac: String = "",
) {
    val maskedSecret: String get() = Secrets.mask(clientSecret)

    fun isConfigured(): Boolean = snLcPresent && clientSecret.trim().isNotEmpty()

    companion object {
        fun fromSettings(
            snLcName: String,
            clientSecret: String,
            deviceMac: String = "",
        ): CxrAuthConfig = CxrAuthConfig(
            snLcPresent = snLcName.isNotBlank(),
            snLcName = snLcName,
            clientSecret = clientSecret,
            deviceMac = deviceMac,
        )
    }
}

data class CxrStatus(
    val state: CxrConnectionState,
    val detail: String,
    val sdkIncluded: Boolean = false,
) {
    val label: String get() = state.label
    val connected: Boolean get() = state.isConnected
}

/** 실제 CXR-M SDK 호출을 감싸는 얇은 연결 인터페이스. (테스트에서는 가짜 구현을 주입한다) */
interface CxrBridge {
    fun isSdkAvailable(): Boolean
    fun isGlassesConnected(): Boolean
    fun openCustomView(viewJson: String): Boolean
    fun updateCustomView(updateJson: String): Boolean
    fun closeCustomView(): Boolean
}

/** SDK 가 없을 때 기본으로 쓰는 정직한 브리지 — 아무것도 연결된 척하지 않는다. */
class UnavailableCxrBridge(
    private val sdkPresent: Boolean = CxrSdkIntegration.isSdkOnClasspath(),
) : CxrBridge {
    override fun isSdkAvailable(): Boolean = sdkPresent
    override fun isGlassesConnected(): Boolean = false
    override fun openCustomView(viewJson: String): Boolean = false
    override fun updateCustomView(updateJson: String): Boolean = false
    override fun closeCustomView(): Boolean = false
}

data class CxrSendResult(
    val ok: Boolean,
    val status: CxrStatus,
    val payload: String = "",
    val message: String = "",
)

/** 실제 .aar · sn.lc · CLIENT_SECRET 을 붙이는 지점을 코드에도 남겨 둔다. */
object CxrSdkIntegration {
    const val EXPECTED_ARTIFACT = "com.rokid.cxr:client-m"
    const val SUGGESTED_VERSION = "1.2.2"
    const val AAR_DIR = "app/libs/"
    const val SN_LC_RES_PATH = "app/src/main/res/raw/sn.lc"
    const val SN_LC_FILES_DIR = "cxr/sn.lc"

    /**
     * 조심스러운 확인용 — SDK 클래스가 클래스패스에 있는지만 본다. 연결로 간주하지 않는다.
     */
    fun isSdkOnClasspath(): Boolean =
        runCatching { Class.forName("com.rokid.cxr.CxrApi"); true }.getOrDefault(false)

    const val INTEGRATION_NOTES: String =
        "① app/libs/ 에 CXR-M .aar(com.rokid.cxr:client-m)를 넣고 app/build.gradle.kts 에 implementation(files(\"libs/client-m-${SUGGESTED_VERSION}.aar\")) 추가 · " +
            "② Rokid 개발자 콘솔(account-web.rokid.com)에서 기기 SN 등록 후 받은 sn.lc 를 app/src/main/res/raw/sn.lc 에 넣거나 앱의 'sn.lc 가져오기'로 저장 · " +
            "③ CLIENT_SECRET 은 설정 탭에서 입력(Keystore 암호화) · " +
            "④ CxrBridge 구현체에서 CxrApi.getInstance().connectBluetooth(...) 연결 후 openCustomView / updateCustomView / closeCustomView 호출 · " +
            "⑤ RokidCxrHudAdapter(구현체)를 앱 컨테이너에 연결하면 상태가 연결됨으로 바뀐다."
}

// ------------------------------------------------------------------ HUD 어댑터

class RokidCxrHudAdapter(
    private val bridge: CxrBridge? = null,
) {
    private var hudOpen: Boolean = false

    val isHudOpen: Boolean get() = hudOpen

    /** 480×640 HUD 에 맞게 글자 수를 자른다. (줄바꿈은 공백으로 합쳐 한 줄 필드에 맞춤) */
    fun sanitize(state: HudRenderState): HudRenderState = HudRenderState(
        live = state.live,
        topic = clampField(state.topic, CxrHudLimits.MAX_TOPIC_CHARS),
        summary = clampField(state.summary, CxrHudLimits.MAX_SUMMARY_CHARS),
        cueCategory = clampField(state.cueCategory, CxrHudLimits.MAX_CUE_BADGE_CHARS),
        cueText = clampField(state.cueText, CxrHudLimits.MAX_CUE_TEXT_CHARS),
        cueDetail = state.cueDetail,
        subtitle = clampField(state.subtitle, CxrHudLimits.MAX_SUBTITLE_CHARS),
        cueVisible = state.cueVisible && state.cueText.isNotBlank(),
        footer = clampField(state.footer, CxrHudLimits.MAX_FOOTER_CHARS),
    )

    fun status(config: CxrAuthConfig): CxrStatus {
        val sdk = bridge?.isSdkAvailable() == true
        if (!config.isConfigured()) {
            val missing = buildList {
                if (!config.snLcPresent) add("sn.lc 파일")
                if (config.clientSecret.isBlank()) add("CLIENT_SECRET")
            }.joinToString(" · ")
            return CxrStatus(
                state = CxrConnectionState.NOT_CONFIGURED,
                detail = "개발자 인증($missing)이 입력되지 않아 CXR-M 직결은 꺼져 있어요. 지금은 폰 화면과 HUD 미리보기로만 동작합니다.",
                sdkIncluded = sdk,
            )
        }
        if (bridge == null || !sdk) {
            return CxrStatus(
                state = CxrConnectionState.SDK_MISSING,
                detail = "인증 정보는 입력됐지만 CXR-M SDK(${CxrSdkIntegration.EXPECTED_ARTIFACT})가 앱에 포함되어 있지 않아 실제 전송은 꺼져 있어요. 지금은 폰/HUD 미리보기 모드입니다.",
                sdkIncluded = false,
            )
        }
        if (!bridge.isGlassesConnected()) {
            return CxrStatus(
                state = CxrConnectionState.GLASSES_NOT_CONNECTED,
                detail = "CXR-M SDK는 포함되어 있지만 로키드 안경이 블루투스로 연결되어 있지 않아요. 지금은 폰/HUD 미리보기 모드입니다.",
                sdkIncluded = true,
            )
        }
        return CxrStatus(
            state = CxrConnectionState.CONNECTED,
            detail = "로키드 안경으로 HUD(480×640)를 전송할 준비가 됐어요.",
            sdkIncluded = true,
        )
    }

    /** HUD 첫 화면(전체 트리)을 만든다. CxrApi.openCustomView 에 그대로 넘기는 JSON. */
    fun buildSelfView(state: HudRenderState, fontScale: HudFontScale = HudFontScale.NORMAL): SelfViewJson {
        val s = sanitize(state)
        val k = fontScale.scale
        val visible = s.cueVisible

        val topic = textView(
            id = ID_TOPIC,
            text = s.topic.ifBlank { "대화 대기 중" },
            textSize = sp(20f, k),
            textColor = HudSpec.GREEN,
            bold = true,
            layoutHeight = "wrap_content",
            marginTop = "2dp",
        )
        val summary = textView(
            id = ID_SUMMARY,
            text = s.summary,
            textSize = sp(13f, k),
            textColor = HudSpec.GREEN_DIM,
            bold = false,
            layoutHeight = "wrap_content",
            marginTop = "4dp",
        )
        val cueCard = SelfViewJson(
            type = "LinearLayout",
            props = linkedMapOf(
                "id" to ID_CUE_CARD,
                "layout_width" to "match_parent",
                "layout_height" to "wrap_content",
                "orientation" to "vertical",
                "backgroundColor" to if (visible) HudSpec.GREEN_CARD else HudSpec.GREEN_TRANSPARENT,
                "paddingStart" to "12dp",
                "paddingEnd" to "12dp",
                "paddingTop" to "10dp",
                "paddingBottom" to "10dp",
                "marginTop" to "16dp",
            ),
            children = listOf(
                textView(
                    id = ID_CUE_BADGE,
                    text = badgeText(s),
                    textSize = sp(12f, k),
                    textColor = HudSpec.GREEN,
                    bold = true,
                    layoutHeight = "wrap_content",
                ),
                textView(
                    id = ID_CUE_TEXT,
                    text = if (visible) s.cueText else "",
                    textSize = sp(19f, k),
                    textColor = HudSpec.GREEN,
                    bold = true,
                    layoutHeight = "wrap_content",
                    marginTop = "4dp",
                ),
            ),
        )
        val subtitle = textView(
            id = ID_SUBTITLE,
            text = s.subtitle,
            textSize = sp(16f, k),
            textColor = HudSpec.GREEN,
            bold = false,
            layoutHeight = "210dp",
            gravity = "bottom",
            marginTop = "18dp",
        )
        val footer = textView(
            id = ID_FOOTER,
            text = s.footer,
            textSize = sp(11f, k),
            textColor = "#9900FF66",
            bold = false,
            layoutHeight = "wrap_content",
            marginTop = "8dp",
        )

        return SelfViewJson(
            type = "LinearLayout",
            props = linkedMapOf(
                "id" to ID_ROOT,
                "layout_width" to "match_parent",
                "layout_height" to "match_parent",
                "orientation" to "vertical",
                "backgroundColor" to HudSpec.BACKGROUND,
                "paddingStart" to "18dp",
                "paddingEnd" to "18dp",
                "paddingTop" to "16dp",
                "paddingBottom" to "14dp",
            ),
            children = listOf(topic, summary, cueCard, subtitle, footer),
        )
    }

    fun buildSelfViewJson(state: HudRenderState, fontScale: HudFontScale = HudFontScale.NORMAL): String =
        buildSelfView(state, fontScale).toJson()

    /**
     * 이전 상태와 비교해 바뀐 TextView 만 UpdateViewJson 으로 만든다.
     * CxrApi.updateCustomView 에 그대로 넘기는 배열 JSON.
     */
    fun buildUpdate(
        prev: HudRenderState?,
        next: HudRenderState,
        fontScale: HudFontScale = HudFontScale.NORMAL,
    ): UpdateViewJson {
        val a = prev?.let { sanitize(it) }
        val b = sanitize(next)
        val k = fontScale.scale
        val updates = ArrayList<UpdateJson>()

        val nextTopic = b.topic.ifBlank { "대화 대기 중" }
        if (a == null || a.topic.ifBlank { "대화 대기 중" } != nextTopic) {
            updates.add(UpdateJson(ID_TOPIC, linkedMapOf("text" to nextTopic)))
        }
        if (a == null || a.summary != b.summary) {
            updates.add(UpdateJson(ID_SUMMARY, linkedMapOf("text" to b.summary)))
        }
        val nextCardColor = if (b.cueVisible) HudSpec.GREEN_CARD else HudSpec.GREEN_TRANSPARENT
        if (a == null || a.cueVisible != b.cueVisible) {
            updates.add(UpdateJson(ID_CUE_CARD, linkedMapOf("backgroundColor" to nextCardColor)))
        }
        val nextBadge = badgeText(b)
        if (a == null || badgeText(a) != nextBadge) {
            updates.add(UpdateJson(ID_CUE_BADGE, linkedMapOf("text" to nextBadge)))
        }
        val nextCueText = if (b.cueVisible) b.cueText else ""
        if (a == null || (if (a.cueVisible) a.cueText else "") != nextCueText) {
            updates.add(UpdateJson(ID_CUE_TEXT, linkedMapOf("text" to nextCueText)))
        }
        if (a == null || a.subtitle != b.subtitle) {
            updates.add(UpdateJson(ID_SUBTITLE, linkedMapOf("text" to b.subtitle)))
        }
        if (a == null || a.footer != b.footer) {
            updates.add(UpdateJson(ID_FOOTER, linkedMapOf("text" to b.footer)))
        }
        return UpdateViewJson(updates)
    }

    fun buildUpdateJson(
        prev: HudRenderState?,
        next: HudRenderState,
        fontScale: HudFontScale = HudFontScale.NORMAL,
    ): String = buildUpdate(prev, next, fontScale).toJson()

    /** 480×640 미리보기와 같은 값을 공식 SDK 전송용으로 쓴다. */
    fun textSizes(fontScale: HudFontScale = HudFontScale.NORMAL): Map<String, String> {
        val k = fontScale.scale
        return linkedMapOf(
            "topic" to sp(20f, k),
            "summary" to sp(13f, k),
            "cueBadge" to sp(12f, k),
            "cueText" to sp(19f, k),
            "subtitle" to sp(16f, k),
            "footer" to sp(11f, k),
        )
    }

    fun openHud(
        config: CxrAuthConfig,
        state: HudRenderState,
        fontScale: HudFontScale = HudFontScale.NORMAL,
    ): CxrSendResult {
        val status = status(config)
        val b = bridge
        if (!status.connected || b == null) {
            return CxrSendResult(ok = false, status = status, message = honestMessage(status))
        }
        val json = buildSelfViewJson(state, fontScale)
        val ok = runCatching { b.openCustomView(json) }.getOrDefault(false)
        if (ok) {
            hudOpen = true
            return CxrSendResult(ok = true, status = status, payload = json, message = "로키드 안경으로 HUD를 보냈어요.")
        }
        return CxrSendResult(
            ok = false,
            status = status.copy(
                state = CxrConnectionState.ERROR,
                detail = "CXR-M SDK가 HUD 열기를 거부했어요. 안경 연결 상태를 확인해 주세요.",
            ),
            payload = json,
            message = "HUD를 보내지 못했어요 · 미연결 · 폰/HUD 미리보기 모드",
        )
    }

    fun updateHud(
        config: CxrAuthConfig,
        prev: HudRenderState?,
        next: HudRenderState,
        fontScale: HudFontScale = HudFontScale.NORMAL,
    ): CxrSendResult {
        val status = status(config)
        val b = bridge
        if (!status.connected || b == null) {
            return CxrSendResult(ok = false, status = status, message = honestMessage(status))
        }
        val update = buildUpdate(prev, next, fontScale)
        if (update.isEmpty) {
            return CxrSendResult(ok = true, status = status, payload = "[]", message = "바뀐 HUD 내용이 없어요.")
        }
        val json = update.toJson()
        val ok = runCatching { b.updateCustomView(json) }.getOrDefault(false)
        if (ok) {
            hudOpen = true
            return CxrSendResult(ok = true, status = status, payload = json, message = "HUD를 갱신했어요.")
        }
        return CxrSendResult(
            ok = false,
            status = status.copy(
                state = CxrConnectionState.ERROR,
                detail = "CXR-M SDK가 HUD 갱신을 거부했어요.",
            ),
            payload = json,
            message = "HUD 갱신 실패 · 미연결 · 폰/HUD 미리보기 모드",
        )
    }

    fun closeHud(config: CxrAuthConfig): CxrStatus {
        val status = status(config)
        val b = bridge
        if (status.connected && b != null && hudOpen) {
            runCatching { b.closeCustomView() }
        }
        hudOpen = false
        return status
    }

    private fun honestMessage(status: CxrStatus): String = when (status.state) {
        CxrConnectionState.NOT_CONFIGURED ->
            "미연결 상태예요 · 설정 → CXR-M 연동에서 sn.lc와 CLIENT_SECRET을 입력하면 준비돼요. 지금은 폰/HUD 미리보기만 동작합니다."
        CxrConnectionState.SDK_MISSING ->
            "미연결 상태예요 · CXR-M SDK가 앱에 포함되지 않아 실제 전송은 꺼져 있어요. 지금은 폰/HUD 미리보기만 동작합니다."
        CxrConnectionState.GLASSES_NOT_CONNECTED ->
            "미연결 상태예요 · 로키드 안경이 블루투스로 연결되어 있지 않아요. 지금은 폰/HUD 미리보기만 동작합니다."
        CxrConnectionState.ERROR ->
            "미연결 상태예요 · 안경 연결을 확인해 주세요. 지금은 폰/HUD 미리보기만 동작합니다."
        CxrConnectionState.CONNECTED -> ""
    }

    private fun textView(
        id: String,
        text: String,
        textSize: String,
        textColor: String,
        bold: Boolean,
        layoutHeight: String,
        marginTop: String? = null,
        gravity: String? = null,
    ): SelfViewJson {
        val props = LinkedHashMap<String, Any?>()
        props["id"] = id.also { require(it.length <= CxrHudLimits.MAX_UPDATE_ID_CHARS) }
        props["layout_width"] = "match_parent"
        props["layout_height"] = layoutHeight
        props["text"] = text
        props["textSize"] = textSize
        props["textColor"] = textColor
        if (bold) props["textStyle"] = "bold"
        if (gravity != null) props["gravity"] = gravity
        if (marginTop != null) props["marginTop"] = marginTop
        return SelfViewJson(type = "TextView", props = props)
    }

    companion object {
        const val ID_ROOT = "root"
        const val ID_TOPIC = "topic"
        const val ID_SUMMARY = "summary"
        const val ID_CUE_CARD = "cueCard"
        const val ID_CUE_BADGE = "cueBadge"
        const val ID_CUE_TEXT = "cueText"
        const val ID_SUBTITLE = "subtitle"
        const val ID_FOOTER = "footer"

        fun badgeText(state: HudRenderState): String {
            if (!state.cueVisible) return ""
            val category = state.cueCategory.trim()
            return if (category.isEmpty()) "힌트" else "$category · 힌트"
        }

        fun clampField(text: String, maxChars: Int): String {
            val flat = text.replace(Regex("\\s+"), " ").trim()
            if (flat.length <= maxChars) return flat
            if (maxChars <= 1) return flat.take(maxChars)
            return flat.take(maxChars - 1).trimEnd() + "…"
        }

        fun sp(base: Float, scale: Float): String = "${(base * scale).toInt().coerceAtLeast(8)}sp"
    }
}
