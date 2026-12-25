package com.jinwoo.rokidhint

import android.app.Application
import android.content.Context
import com.jinwoo.rokidhint.api.GeminiClient
import com.jinwoo.rokidhint.core.RokidCxrHudAdapter
import com.jinwoo.rokidhint.core.UnavailableCxrBridge
import com.jinwoo.rokidhint.data.PrepNoteStore
import com.jinwoo.rokidhint.data.SessionStore
import com.jinwoo.rokidhint.data.SettingsRepository

/**
 * 수동 DI 컨테이너 — 작은 앱이라 DI 프레임워크 없이 구성한다.
 *
 * CXR-M 실제 연결을 켤 때는 [cxrAdapter] 에 CxrBridge 구현체를 넘긴다.
 * (app/libs/ 에 CXR-M .aar 추가 · sn.lc · CLIENT_SECRET — CxrSdkIntegration 주석 참고)
 */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    val settingsRepository: SettingsRepository = SettingsRepository(appContext)
    val prepNoteStore: PrepNoteStore = PrepNoteStore(appContext)
    val sessionStore: SessionStore = SessionStore(appContext)
    val geminiClient: GeminiClient = GeminiClient()
    val cxrAdapter: RokidCxrHudAdapter = RokidCxrHudAdapter(UnavailableCxrBridge())
}

class RokidHintApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
