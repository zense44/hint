# 자비스 v6.0.1 (Jarvis Pro)

젠틀몬스터 스마트 안경(Android XR Projected 디스플레이)에서 “자비스”라고 부르면 동작하는 한국어 음성 AI 비서.
제미나이가 만든 `GlassesProVision` / 자비스 v5.2 APK의 기능 명세를 바탕으로 **처음부터 다시 만든 v6.0**이다.

- 패키지: `com.jinwoo.jarvispro` · 앱 이름 `자비스`
- 버전: `versionName 6.0.1` / `versionCode 7`
- `minSdk 34` (Android 14) · `targetSdk 36` · `compileSdk 36` (Android 16)
- 툴체인: AGP 8.13.2 · Kotlin 2.2.21 · Compose BOM 2025.12.01 · JDK 17 · Gradle 8.13
- 서명: 디버그 키(APK Signature Scheme v2) — `app-debug.apk`

## v5.2에서 무엇이 달라졌나

| # | v5.2 문제 | v6.0 해결 |
|---|---|---|
| 1 | 패키지명 `com.example.glassesprovision` | `com.jinwoo.jarvispro` |
| 2 | `maxOutputTokens=512`(테스트 80)+thinking 미제어 → 빈 응답·잘림 | 본답변 **2048**, 연결 테스트 **256**, 라우터 `thinkingBudget=0`·8토큰, temperature 1.0 |
| 3 | `thought: true` 파트를 그대로 읽음 | `GeminiResponseParser`가 thought 파트를 완전히 버림(단위 테스트) |
| 4 | `finishReason`/`promptFeedback` 미확인 | 차단·안전·토큰 소진·빈 응답별 한국어 사유 안내 + TTS 안내 |
| 5 | 모든 오류에서 4개 모델 순차 폴백(최대 70초) | 401/403 즉시 중단, 404/400만 폴백, 429/5xx는 같은 모델 1회 재시도 후 폴백 1회 |
| 6 | 커스텀 모델명 검증 없음(경로 인젝션) | `^[A-Za-z0-9._-]{1,128}$` 검증, 위반 시 저장·요청 거부 |
| 7 | “초고화질 원본”이 실제로는 3840px·q98 재인코딩, Bitmap 전체 디코드 | 무압축 ON: **원본 JPEG 바이트 그대로** 전송(디코드 없음, 20MB 한도) / OFF: 2048px·q88 압축 |
| 8 | `BLUETOOTH_CONNECT` 권한(Bluetooth API 미사용) | **완전 제거** |
| 9 | `android.hardware.camera` implied-required=true | `<uses-feature required="false">` 명시로 카메라 없는 기기에서도 설치 가능 |
| 10 | 백그라운드 불가(화면 내리면 호출어 죽음) | `JarvisVoiceService`(마이크 포그라운드 서비스) + `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS` — 알림에서 일시정지/계속/종료 |
| 11 | 모노크롬 다크 고정, 테마 전환 없음 | **파스텔 핑크 다크 기본**(`#120E14`/`#1D1520`/`#F7B6CF`) + 모노크롬 다크 전환 스위치 |
| 12 | 왼쪽 스와이프 뒤로가기 없음 | `EdgeSwipeBackContainer`(왼쪽 28dp → 오른쪽 56dp 스와이프) 모든 화면 + 시스템 BackHandler |
| 13 | edge-to-edge insets 없음 | `enableEdgeToEdge()` + `WindowInsets.safeDrawing` + `imePadding()` |
| 14 | 10.5~12sp 보조텍스트·대비 4.25:1 | 최소 13sp, 팔레트 전 색이 배경 대비 WCAG AA 4.5:1 이상(단위 테스트로 검증) |
| 15 | TTS 초기화 결과 미확인 | TTS onInit 결과·한국어 지원 여부를 실제 상태로 표시(실패 사유 포함), 목소리/속도/높낮이/미리 듣기 |
| 16 | 평문 폴백·deprecated security-crypto | Android Keystore **AES-256-GCM** 직접 암호화, 실패 시 평문 저장 경고 표시 |
| 17 | 진단 로그에 질문/답변 원문 평문 저장 | “민감 원문 저장 제외”(기본 켜짐) 시 글자 수만 기록, 로그는 최근 50줄 링버퍼 |
| 18 | (요청) 호출어 응답 | 호출어 감지 시 **`res/raw/jarvis_ready.mp3`** (“네! 자비스 준비되었습니다!”) MediaPlayer 재생, 실패 시 TTS **“네, 자비스 준비되었습니다.”** 폴백 + HUD 표시 |
| 19 | 불필요한 테스트 레이아웃 잔여 | 없음(Compose 단일 UI) |

## v6.0.1 변경 (2026-01-02)

- Gemini 2.5 모델 단종(`gemini-2.5-flash is no longer available to new users`) 대응:
  - 기본 모델 **`gemini-4-hydrogen`**, 라우터/폴백 **`gemini-3.5-flash-lite`**
  - 선택 목록 **`gemini-4-hydrogen` / `gemini-3.8-flash` / `gemini-3.5-flash-lite` / `gemini-helium`** + 직접 입력
  - SharedPreferences에 저장된 `gemini-2.5-*` 값은 앱 시작 시(**`SettingsStore` init**) 자동으로 `gemini-4-hydrogen`으로 이전(`GeminiModels.migrateLegacy`)
- 기존 기능(파스텔 핑크 다크, 왼쪽 스와이프 뒤로가기, 내장 음성 `jarvis_ready.mp3` + "네, 자비스 준비되었습니다.", `maxOutputTokens 2048`, `thought: true` 필터, 무압축 원본 전송, FGS, Android XR Projected) 그대로 유지

## 기능

### 휴대폰 앱 (`MainActivity`)
- **홈**: 세션 상태·TTS 상태·모델·API 키 상태·수평계 기본값·테마 요약, `한 번 물어보기`, `잠시 멈추기/계속 듣기`, `안경용 자비스 열기`, 상시 대기 서비스 스위치, 최근 답변, 권한 상태/일괄 허용/앱 설정, 카메라 테스트·설정 이동
- **설정**
  - Gemini API 키(비밀번호 마스킹, 빈칸 저장 시 기존 키 유지, 삭제, Keystore 암호화 상태 표시, API 연결 테스트)
  - 모델: `gemini-4-hydrogen`(기본) / `gemini-3.8-flash` / `gemini-3.5-flash-lite`(라우터·폴백) / `gemini-helium` / 직접 입력(검증) — 저장된 `gemini-2.5-*` 값은 앱 시작 시 `gemini-4-hydrogen`으로 자동 이전
  - 한국어 TTS 목소리 목록·속도·높낮이·미리 듣기·호출어 응답 듣기
  - 초고화질 무압축 원본 토글(실제 동작 그대로 라벨링)
  - 호출어 없이 2단 판별, 대화 DND(15초 침묵 후 답변), 오디오 전용 절전, 수평계 기본 표시
  - 모노크롬 다크 전환 스위치
  - 안경용 자비스 열기, 카메라 테스트, 권한 일괄 요청
- **진단**: 민감 원문 저장 제외 토글, 최근 질문/답변 요약(메모리만), 최근 50줄 로그·복사·지우기, 지난 크래시 1회 표시 후 삭제

### 카메라 테스트 (`CameraTestScreen`)
- CameraX 미리보기 + 촬영 → 해상도·크기·JPEG 여부와 현재 설정이 적용할 전송 정책(원본 그대로 / 2048px 압축 / 거절)을 실제로 보여줌
- `이 사진으로 자비스에게 묻기` → 실제 비전 질문 흐름으로 전송(히스토리 포함)

### 안경 HUD (`ProjectedMainActivity`)
- 매니페스트: `requiredDisplayCategory="android.hardware.display.category.XR_PROJECTED"`, `XR_PROJECTED_LAUNCHER` 카테고리, `androidx.xr.projected:projected:1.0.0-alpha16` 사용
- `ProjectedContext.createProjectedActivityOptions()`로 안경 화면에 실행, 안경 연결 상태·이름 표시. 안경이 없으면 같은 HUD를 휴대폰에서 미리 보기(동일 동작 폴백)
- 상태 HUD(호출어 대기/듣고 있어요/생각 중/답하는 중/오류), 큰 글자(24~28sp)와 답변 22sp
- 호출어 “자비스 / 자비스야 / 헤이 자비스 / 야 자비스” → 녹음 응답 재생 후 8초 듣기 창
- 2단 판별(호출어 없는 말 → `gemini-3.5-flash-lite` 라우터 YES/NO), 대화 DND, 대화 히스토리 8턴
- 음성 명령: 카메라/사진/이거 뭐야 → 촬영 후 비전 질문, 카메라 꺼, 수평계 켜/꺼/영점, 오디오 전용 절전(화면 꺼)/화면 켜, 밀린 알림 확인, 그만 듣기, 종료, 도움말
- 수평계 오버레이(가속도 센서, 영점 보정, 수평 표시)
- Partial WakeLock(1시간, 30분마다 갱신) + `FLAG_KEEP_SCREEN_ON`(절전 모드에선 해제)

### 호출어 상시 대기 서비스 (`JarvisVoiceService`)
- `foregroundServiceType="microphone"` 포그라운드 서비스, 저중요·무음 알림
- 알림 동작: `일시정지` ↔ `계속 듣기`, `종료`
- 화면을 내리거나 다른 앱을 써도 호출어 대기

## 빌드·테스트

```bash
export JAVA_HOME=/workspace/.cache/toolchain/jdk-17.0.21.1+2
export ANDROID_HOME=/workspace/.cache/android-sdk
export GRADLE_USER_HOME=/workspace/.cache/gradle
./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon --max-workers=1
```

- 단위 테스트 **96개 / 12개 클래스 전부 통과**
  - `GeminiResponseParserTest`(13) · `GeminiRequestBuilderTest`(10, HistoryPolicy 포함) · `GeminiModelsTest`(7) · `ImageCapturePolicyTest`(12) · `WakeWordMatcherTest`(10, 호출어 응답 `WAKE_ACK`·`WakeAckPolicy`·`WakeAckFlow` 포함) · `VoiceCommandRouterTest`(8) · `RouterDecisionParserTest`(3) · `AppPaletteTest`(7, WCAG 대비) · `LevelMathTest`(7) · `SettingsPolicyTest`(7) · `DiagPolicyTest`(6) · `EdgeSwipeBackTest`(6)

## 소스 구조

```
app/src/main/java/com/jinwoo/jarvispro/
  core/      순수 Kotlin 정책(단위 테스트 대상): GeminiModels, GeminiResponseParser,
             GeminiRequestBuilder(+HistoryPolicy), ImageCapturePolicy, WakeWordMatcher,
             VoiceCommandRouter, RouterDecisionParser, WakeAckPolicy/WakeAckFlow, VoicePrompts,
             AppPalette(+ContrastMath), LevelMath, SettingsPolicy, DiagPolicy, EdgeSwipeBack
  data/      KeyVault(Android Keystore AES-GCM), SettingsStore, DiagLog, CrashLogger
  net/       GeminiClient (OkHttp, x-goog-api-key, 재시도·폴백 정책)
  voice/     VoiceEngine, TtsEngine, SttEngine, WakeAckPlayer, ImageCompressor, JarvisVoiceService
  camera/    PhotoCapturer(CameraX), CameraPreviewController
  sensor/    LevelSensor
  ui/        theme, components, MainActivity 화면들(Settings, Diag, CameraTest), glasses/GlassesHud
app/src/main/res/raw/jarvis_ready.mp3   호출어 응답 “네! 자비스 준비되었습니다!” (진우님 선택 음성)
```

## 실기기에서 아직 확인하지 못한 것

- 이 빌드 환경에는 기기·에뮬레이터가 없어 **컴파일·단위 테스트만** 검증했다. STT/TTS/카메라/포그라운드 서비스/안경 Projected 디스플레이는 실기기에서 처음 동작한다.
- 안경(Android XR Projected)이 연결됐을 때 `ProjectedContext` 기반 안경 카메라 촬영과 HUD 표시는 안경 실기기가 없어 미검증이며, 실패하면 휴대폰 카메라/휴대폰 화면으로 자동 폴백한다.
- API 키는 사용자가 설정 화면에서 입력해야 한다(하드코딩 키 없음).
