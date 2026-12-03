# AGENTS.md

이 저장소는 개인 직접 설치용 Android SSH 터미널 앱(`com.personal.terminal`)을 구현한다.
하나의 `tmux` 윈도우에 하나의 작업을 두는 워크플로우에 맞춰 터치스크린과 외장 키보드 입력을 설계한다.
공개 배포용 온보딩, 분석 SDK, 클라우드 동기화, 팀 권한 관리, 앱 자체 분할 화면은 범위 밖이다.
전체 계층 구조와 호출 방향은 [README.md의 구성 요약](README.md#구성-요약)을 따른다.

## 작업별 진입점

구체적인 분기 조건, 타임아웃, 재시도 정책, 의존성 버전은 문서에 중복해 적지 않고 아래 소스 파일과 `gradle/libs.versions.toml`에서 직접 확인한다.

| 작업 영역 | 먼저 열 파일 (`app/src/main/java/com/personal/terminal/`) | 관련 단위 테스트 (`app/src/test/java/com/personal/terminal/`) |
| :--- | :--- | :--- |
| 앱 조립·생명주기·잠금 | `AppContainer.kt`, `TerminalApp.kt`, `MainActivity.kt` | — |
| SSH 연결·재연결·Known Hosts | `domain/ssh/SshSessionController.kt`, `domain/ssh/SshSessionManager.kt`, `domain/ssh/KnownHostVerifier.kt`, `adapter/ssh/JschSshTransport.kt`, `adapter/ssh/NetworkReconnectObserver.kt`, `adapter/ssh/SshSessionService.kt` | `domain/ssh/SshDomainTest.kt` |
| 터미널 렌더링·URL 열기·IME | `adapter/terminal/TermlibTerminalSink.kt`, `adapter/terminal/TerminalImeInputView.kt`, `domain/input/ImeCompositionEngine.kt`, `ui/terminal/TerminalScreen.kt` | `domain/input/ImeCompositionEngineTest.kt` |
| 단축키 바·`tmux` 입력·스와이프 | `domain/input/TerminalUiReducer.kt`, `domain/input/TmuxInputEncoder.kt`, `domain/input/ExtraKeyListEditor.kt`, `domain/input/TwoFingerSwipeClassifier.kt`, `ui/terminal/ExtraKeysBar.kt` | `domain/input/TerminalInputDomainTest.kt`, `domain/input/ExtraKeyListEditorTest.kt` |
| 터치 커서 이동·마우스 보고 | `domain/input/TerminalMouseTracker.kt`, `domain/input/TerminalTouchRouter.kt` | `domain/input/TerminalTouchDomainTest.kt` |
| 브래킷 붙여넣기·생체 잠금·스니펫 | `domain/input/PasteEncoder.kt`, `domain/input/AppLockPolicy.kt`, `adapter/crypto/BiometricAuthHelper.kt`, `ui/terminal/SnippetsSheet.kt` | `domain/input/Phase2DomainTest.kt` |
| 호스트·키체인·DB·암호화 | `domain/model/ConnectionModels.kt`, `adapter/db/TerminalDatabase.kt`, `adapter/db/RoomMappers.kt`, `adapter/db/RoomVaultStore.kt`, `adapter/crypto/AndroidKeystoreCipher.kt`, `adapter/crypto/BouncyCastleSshKeyService.kt` | `domain/model/DomainModelTest.kt`, `adapter/db/RoomMappersTest.kt`, `adapter/crypto/BouncyCastleSshKeyServiceTest.kt` |

## 코드만 읽어서는 놓치기 쉬운 제약

- 비밀값 저장: **개인키, 암호구문, 비밀번호는 `AndroidKeystoreCipher`(AES-256-GCM)로 암호화한 값만 Room에 저장하며 평문을 디스크나 로그에 남기지 않는다.**
- Room 마이그레이션: **실기기에 저장된 호스트·키체인·단축키·스니펫이 지워지지 않도록 `TerminalDatabase` 버전을 올릴 때는 파괴적 마이그레이션 대신 명시적 `Migration`을 추가한다.**
- 계층 경계: `domain/`은 Android·Compose·Room·JSch·`termlib`·BouncyCastle을 import하지 않고, `ui/`는 Room·JSch·BouncyCastle·`adapter.db` 내부 타입에 직접 의존하지 않는다.
- BouncyCastle 교체: Android 기본 `BC` 프로바이더에는 Ed25519 지원이 빠져 있으므로 `TerminalApp.registerBouncyCastle`이 앱 시작 시 기존 `BC` 프로바이더를 제거하고 `bcprov-jdk18on`을 등록한다.
- 액티비티 재생성 방지: `AndroidManifest.xml`의 `MainActivity`는 폴더블 접힘·펼침, 화면 회전, 외장 키보드 연결 시 입력 포커스와 터미널 상태가 초기화되지 않도록 `configChanges`와 `resizeableActivity="true"`를 유지한다.
- 백그라운드 세션 유지: `SshSessionService`는 Android 15 이상 `dataSync` 누적 시간 제한을 피하기 위해 `FOREGROUND_SERVICE_SPECIAL_USE`를 사용한다.
- 소프트 키보드 IME 경로: 삼성 키보드 한글·예측 조합 중 스페이스 입력 시 마지막 글자가 누락되는 문제를 막기 위해 `Terminal`에는 `showSoftKeyboard = false`를 넘기고, `TerminalImeInputView`와 `ImeCompositionEngine`이 조합 중인 글자를 버퍼에 보관했다가 확정·공백·단축키 입력 시 UTF-8 바이트로 전송한다.
- `termlib` 커서·마우스 보완: `termlib` 공개 `TerminalEmulator` 인터페이스에는 커서 위치 조회와 마우스 보고가 없으므로, `TermlibTerminalSink`가 내부 스냅샷에서 커서 좌표를 읽고 `TerminalMouseTracker`가 SSH 출력의 DEC private mode를 추적하며 `TerminalTouchRouter`가 탭·휠 입력을 SGR/X10 마우스 시퀀스나 방향키로 변환한다.

## 검증과 작업 규칙

- 변경 작업은 새 브랜치에서 진행해 PR로 올리고 `main`에 직접 커밋하거나 푸시하지 않는다.
- 코드를 바꾼 뒤에는 아래 두 명령을 실행해 경계 위반 0건, 컴파일 경고 0건, 단위 테스트 전체 통과를 확인한다.

```bash
python3 scripts/verify_architecture.py
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

- 한국어 문서 문체는 `README.md`에 합니다체, `AGENTS.md`와 코드 주석에 한다체를 쓰고 Markdown 본문은 한 줄에 한 문장을 유지한다.
