# 🕶️ 로키드 힌트 (Rokid Hint)

진우님 전용 독립 Android 앱 · `com.jinwoo.rokidhint` · `versionCode 1` · `versionName 1.0.0`

**Rokid Glasses 2 (RV301)** 의 마이크로 LED HUD(480×640)와 함께 쓰는 실시간 대화 힌트 앱입니다.
화면 없는 젠틀몬스터 아이웨어용 '메모 글래스'와 분리해, HUD가 있는 로키드 글래스 전용으로 새로 만든 첫 버전입니다.
이븐 G2의 `Conversate`(대화 중 AI 힌트)처럼, 대화를 듣고 7가지 카테고리로 짧은 힌트를 띄웁니다.

> **정직한 상태 표시**: 로키드 공식 `CXR-M` 직결에 필요한 `sn.lc` · `CLIENT_SECRET` · CXR-M SDK(`.aar`) · 안경 블루투스 연결이 모두 있지 않으면 앱은 절대로 "연결됨"이라고 표시하지 않습니다. 항상 **`미연결 · 폰/HUD 미리보기 모드`** 로만 표시하고, 폰 화면의 480×640 초록 HUD 미리보기로 동작합니다.

## 기능 요약

| 구분 | 내용 |
| --- | --- |
| 대화 탭 | 대화 시작/종료, 실시간 자막, 사전 노트 선택, 입력 장치(폰 마이크/블루투스(안경))·언어(ko-KR/en-US) 전환, 듣기 일시정지, 자막 숨기기/보이기, 타이핑 테스트 입력, **샘플 대화 시뮬레이션**(API 키 없이 바로 체험) |
| AI Cues — 7대 카테고리 | `지식`(개념 설명) · `표현`(답변 추천) · `검증`(팩트체크) · `이해`(배경·인물) · `기억`(이전 맥락) · `계산`(수치·단위) · `실행`(액션 아이템). 카테고리 뱃지 + 1~2줄 핵심 요약, 탭하면 상세 보기. 자동 팝업 ON/OFF, 표시 유지 시간 3/5/8/12/15초, 카테고리별 켜기/끄기 |
| 실시간 자막 | Android `SpeechRecognizer` 연속 인식. `onResults`·일시적 오류(NO_MATCH·SPEECH_TIMEOUT·네트워크 등) 시 백오프 자동 재시작, 권한/마이크/언어 오류는 명확한 한국어 안내. 블루투스(안경) 마이크는 SCO/Communication 라우팅 시도 + 안내 문구 표시 |
| 사전 노트 | 대화 전 배경·상대방·내 입장·핵심 질문·참고 자료 메모(**최대 5,000자**), 여러 개 저장·수정·삭제, `.txt` 파일 가져오기(`ACTION_OPEN_DOCUMENT`), 대화 시작 시 1개를 불러와 Gemini 프롬프트에 배경 정보로 포함 |
| 대화 종료 자동 리캡 | 한 줄 요약 · 핵심 결론 · 상세 논의 · 할 일(액션 아이템) · 인사이트(대화 목적 달성 여부·다음 질문 제안). API 키가 없거나 실패해도 자막을 버리지 않고 폴백 리캡으로 저장 |
| 기록 탭 | 날짜·제목·사전 노트명·모델·전체 자막·생성된 힌트 목록(Cue List)·리캡을 `filesDir/sessions.json` 에 로컬 저장. 열람 · 삭제(두 번 확인) · 공유(`ACTION_SEND`) |
| HUD 탭 / 전체화면 HUD | 로키드 마이크로 LED 비율 **480×640 세로 · 배경 `#000000` · 포인트 `#00FF66`** 모노크롬 그린 HUD 미리보기. 상단 현재 주제/AI 요약, 중앙 AI 힌트 카드(유지 시간 후 자동 페이드아웃), 하단 실시간 자막. 글자 크기(작게/보통/크게/매우 크게) · 밝기(25~100%) · 조용한 이어폰 TTS 힌트(한국어 `TextToSpeech`) ON/OFF · HUD 미러링/플로팅 안내 |
| `RokidCxrHudAdapter` | CXR-M SDK의 `SelfViewJson` / `UpdateViewJson` 구조와 호환되는 **순수 Kotlin JSON 생성기**. `LinearLayout`/`TextView` 트리, 글자 수 제한(주제 40 · 요약 72 · 뱃지 22 · 힌트 110 · 자막 120 · 푸터 28자), 바뀐 필드만 담는 `{"action":"update","id":...,"props":{...}}` 배열, 연결 인터페이스 `CxrBridge`, 정직한 상태 판정 |
| Gemini API | 기본 모델 **`gemini-3.8-flash`** (칩: `gemini-3.8-flash`, `gemini-2.5-flash`, `gemini-2.5-pro` + 직접 입력). `maxOutputTokens` 2,048(최소 1,024 보장) · JSON 응답 모드 · 안전한 JSON 파싱/폴백 · 한국어 오류 안내 · 연결 테스트 · 키 없이 체험하는 샘플 대화 시뮬레이션 |
| 앱 내 권한 관리 | `RECORD_AUDIO`, `POST_NOTIFICATIONS`(Android 13+), `BLUETOOTH_CONNECT`(Android 12+), 선택적 `SYSTEM_ALERT_WINDOW` 상태 확인 + 앱 안에서 바로 요청 버튼 + `앱 설정 열기` 보조 버튼 |
| 디자인 · 제스처 | 기본 **프리미엄 다크**(딥 그라파이트 `#0D1017` · 보더리스 카드 `#161B24` · 아이스 블루 `#60A5FA`), 설정에서 **파스텔 핑크 다크(동동 감성)** 전환. **왼쪽 끝(0~28dp) 스와이프 뒤로가기**(아이폰 스타일)를 사전 노트 편집 · 대화 기록 상세 · 전체화면 HUD 등 모든 하위 화면에 내장. 하단 5탭: 대화 / 사전 노트 / 기록 / HUD / 설정. 100% 한국어 UI |

## 빌드 · 테스트

```bash
# 단위 테스트 + debug APK (로컬 검증)
export JAVA_HOME=/workspace/.cache/toolchain/jdk-17.0.21.1+2
export GRADLE_USER_HOME=/workspace/.cache/gradle
./gradlew testDebugUnitTest assembleDebug --offline --no-daemon

# 산출물
app/build/outputs/apk/debug/app-debug.apk
```

- 도구 체인: AGP 8.13.2 · Kotlin 2.2.21 · Compose BOM 2025.12.01 · compileSdk/targetSdk 36 · minSdk 26 · JDK 17
- 단위 테스트 **98개 / 6개 클래스 전부 통과** (`app/src/test/java/com/jinwoo/rokidhint/core/`):
  - `CueParserTest` — 7대 카테고리 JSON 파싱·영문/별칭·코드 펜스·카테고리 필터·글자 수 제한·폴백·리캡 파싱/폴백
  - `RokidCxrHudAdapterTest` — `SelfViewJson`/`UpdateViewJson` 구조·노드 id 규칙·초록 팔레트·글자 제한·글자 크기·연결 상태 정직성·브리지 호출
  - `SessionCodecTest` — 사전 노트 5,000자 제한·사전 노트/세션(리캡 포함) 직렬화·공유 본문
  - `SwipeBackLogicTest` — 왼쪽 끝 28dp · 화면 30% · 빠른 플릭 판정
  - `ApiPayloadsTest` · `PromptTemplatesTest` — Gemini 요청 본문·응답 파서·에러 매핑·프롬프트·샘플 시뮬레이션

## CXR-M 실제 직결을 켜는 지점 (지금은 꺼져 있음)

이 저장소에는 `com.rokid.cxr:client-m` 공식 SDK 바이너리(`.aar`)와 `sn.lc`·`CLIENT_SECRET` 이 들어 있지 않습니다.
그래서 설정에서 인증을 입력해도 상태는 **`미연결 · 폰/HUD 미리보기 모드`** 로만 표시됩니다. 실제 직결은 아래 다섯 단계를 거쳐 켭니다.

1. **SDK `.aar` 추가** — `app/libs/` 에 CXR-M `.aar`(예: `client-m-1.2.2.aar`)를 넣고 `app/build.gradle.kts` 에
   `implementation(files("libs/client-m-1.2.2.aar"))` 를 추가합니다(사설 Maven이 있으면 그 좌표 사용).
2. **`sn.lc` 인증 파일** — Rokid 개발자 콘솔(`https://account-web.rokid.com`, 실명·개발자 인증 후 기기 SN 등록)에서 받은 `sn.lc` 를
   `app/src/main/res/raw/sn.lc` 에 넣거나, 앱의 설정 → CXR-M 연동 → `sn.lc 가져오기`로 `filesDir/cxr/sn.lc` 에 둡니다.
3. **`CLIENT_SECRET`** — 설정 → CXR-M 연동에서 입력합니다(Android Keystore AES-256-GCM 암호화 저장, 백업 제외).
4. **`CxrBridge` 구현** — `RokidCxrHudAdapter` 가 쓰는 인터페이스(`isSdkAvailable`, `isGlassesConnected`, `openCustomView`, `updateCustomView`, `closeCustomView`)를 CXR-M SDK로 구현합니다.
   예: `CxrApi.getInstance().connectBluetooth(context, socketUuid, mac, callback, readRawFile(context), CLIENT_SECRET)` 연결 후
   `openCustomView(viewJson)` / `updateCustomView(updateJson)` / `closeCustomView()` 호출. 안경 MAC은 설정의 선택 입력란에 넣습니다.
5. **앱 컨테이너에 연결** — `RokidHintApp.kt` 의 `AppContainer` 에서 `RokidCxrHudAdapter(UnavailableCxrBridge())` 를 `RokidCxrHudAdapter(실제브리지)` 로 바꾸면 상태가 조건을 모두 만족할 때만 `연결됨 · CXR-M HUD 전송 중` 으로 바뀝니다.

관련 코드: `app/src/main/java/com/jinwoo/rokidhint/core/RokidCxrHudAdapter.kt` (`CxrBridge`, `CxrSdkIntegration`, `CxrHudLimits`)
CXR-M 커스텀 뷰 프로토콜: `LinearLayout`/`RelativeLayout`/`TextView`/`ImageView`, 열기=뷰 트리 JSON, 갱신=`[{"action":"update","id":"...","props":{...}}]`, 안경 HUD는 초록 채널 위주 렌더링.
HUD 노드 id: `root` · `topic` · `summary` · `cueCard` · `cueBadge` · `cueText` · `subtitle` · `footer`.

> 참고: Android 화면 미러링이나 안경 공식 앱의 미러링 기능으로 폰의 **전체화면 HUD**를 그대로 띄우는 방법도 안내합니다(기기·펌웨어 지원에 따라 다름). 이때는 CXR-M SDK·인증이 필요 없습니다.

## 프로젝트 구조

```
app/src/main/java/com/jinwoo/rokidhint/
  MainActivity.kt · RokidHintApp.kt (수동 DI 컨테이너)
  core/      Models(CueCategory·PrepNote·SessionRecord·HudSpec…) · MiniJson · CueParser
             PromptTemplates · SessionCodec(공유 본문 포함) · SampleSimulation
             ApiPayloads · ApiResponseParser · ApiErrors · Secrets · Formatters
             SwipeBackLogic · RokidCxrHudAdapter(CXR-M JSON·브리지·정직한 상태)
  data/      SettingsRepository(AppSettings) · SecretCipher(Keystore AES-GCM)
             PrepNoteStore(prep_notes.json) · SessionStore(sessions.json)
  api/       GeminiClient(OkHttp · generateContent · 연결 테스트 · 힌트/리캡 요청)
  speech/    LiveSpeechRecognizer(연속 인식 · 자동 재시작 · 블루투스 SCO 라우팅)
             TtsSpeaker(한국어 TTS 힌트)
  ui/        MainScreen(5탭·하위 화면 스택·스와이프 뒤로) · RokidHintViewModel
             ConversationTab · PrepNotesTab(+편집기) · RecordsTab(+상세)
             HudTab(+전체화면 HUD) · HudPreview(480×640 초록 HUD) · SettingsTab
             theme/Theme.kt(프리미엄 다크 ↔ 파스텔 핑크 다크)
             components/ 위젯 · 벡터 아이콘 · EdgeSwipeBackContainer
  util/      클립보드 · 공유(ACTION_SEND) · 문서 선택기 읽기
app/src/test/java/com/jinwoo/rokidhint/core/   JUnit 단위 테스트
```

## 개인정보 · 보안

- `android:allowBackup="false"` + `dataExtractionRules` 로 API 키 · `sn.lc` · `CLIENT_SECRET` · 대화 기록을 백업/기기 이전 대상에서 제외
- Gemini API 키와 `CLIENT_SECRET` 은 Android Keystore AES-256-GCM 키로 암호화해 SharedPreferences 에 저장하고, 화면에는 앞뒤 4자리만 표시(마스킹)
- `sn.lc` 는 앱 전용 저장소(`filesDir/cxr/sn.lc`)에만 보관하고 내용을 로그에 남기지 않음
- 평문 HTTP 금지(`usesCleartextTraffic="false"`), 외부로 나가는 호출은 Gemini API(`generativelanguage.googleapis.com`)뿐
- 사전 노트와 대화 기록은 이 기기 `filesDir` 의 JSON 파일에만 저장
- API 키 · 비밀 값은 로그와 오류 메시지에 남기지 않음
