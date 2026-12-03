# Terminal — Android SSH 터미널 앱 명세서

- 앱 이름: `Terminal`
- 대상: 개인 직접 설치용 앱(Play Store 배포용 온보딩, 분석 SDK, 클라우드 계정은 포함하지 않는다.)
- 플랫폼: Android(Kotlin, Jetpack Compose, Material 3)
- 설계 방향: 로컬 우선(local-first) 다크 테마 기반 SSH 클라이언트로, 하나의 `tmux` 윈도우에 하나의 작업을 두는 워크플로우에 맞춰 터치스크린과 Bluetooth/USB 외장 키보드 입력을 설계한다.

---

## 1. 제품 목표와 범위

### 해결하려는 문제
기존 Android SSH 앱은 두 극단으로 나뉜다.
- Termius는 UI와 확장 키 바 완성도가 높지만, 클라우드 계정·팀 동기화·유료 구독 구조가 무겁고 `tmux` 단축키를 누를 때 `Ctrl` → `b` → 동작 키 순으로 여러 번 탭해야 한다.
- ConnectBot이나 Termux는 가볍거나 기능이 강력하지만, 호스트·키 저장소 UX나 모바일 친화적 `tmux` 윈도우 전환 조작이 부족하다.

### 핵심 목표
1. 터치스크린에서 `tmux` 윈도우를 빠르게 전환한다.
   이전·다음·직전 윈도우 전환, 윈도우 목록, 새 윈도우 생성, 이름 변경, `0~9` 번호 직접 이동, 두 손가락 가로 스와이프를 적은 탭 수로 실행할 수 있게 한다.
   전역 또는 호스트별 프리픽스(`Ctrl+b`, `Ctrl+x`, `Ctrl+a`, `Ctrl+Space`, 사용자 지정 조합)를 지원한다.
2. 터치 입력과 Bluetooth/USB 외장 키보드를 자연스럽게 전환한다.
   소프트 키보드 위에는 확장 키 바와 `tmux` 빠른 바를 붙이고, 외장 키보드가 연결되면 소프트 키보드를 자동으로 숨기면서 물리 단축키를 터미널에 직접 전달한다.
3. 서버와 SSH 키를 기기 안에 안전하게 저장한다.
   **모든 개인키, 암호구문, 비밀번호는 Android Keystore의 AES-256-GCM 키로 암호화해 로컬에 저장하며, 평문 비밀값은 디스크나 로그에 기록하지 않는다.**
4. 모바일 환경에서도 세션을 안정적으로 유지한다.
   Foreground Service로 백그라운드 전환 시 SSH 소켓을 유지하고, 네트워크가 끊겼을 때 상단 배너의 `Reconnect` 버튼으로 다시 연결해 원격 `tmux` 세션에 복귀한다.

### 범위 밖(Non-Goals)
- 공개 앱 배포용 기능(온보딩 투어, 분석·크래시 수집 SDK, Play Store 결제)
- 클라우드 계정과 원격 동기화 서버
- 팀 워크스페이스 및 권한 관리(RBAC)
- Telnet, USB 시리얼, Mosh 프로토콜
- AI 명령 추천 및 AWS·GCP·Azure 호스트 자동 가져오기
- 앱 자체의 분할 화면(멀티태스킹은 원격 `tmux` 윈도우로 처리하고, 앱 탭은 서로 다른 SSH 세션 전환에 사용한다.)

---

## 2. 아키텍처와 경계 규칙

앱은 순수 도메인 코어(`domain/`), 외부·프레임워크 어댑터(`adapter/`), 화면 계층(`ui/`)의 세 층으로 나눈다.
경계 규칙은 [verify_architecture.py](scripts/verify_architecture.py)로 자동 검사한다.

- `domain/`은 Android·Compose·Room·JSch·`termlib`·BouncyCastle을 import하지 않는다.
- `ui/`는 Room 엔티티·JSch·BouncyCastle·`adapter.db` 내부 타입에 의존하지 않는다.
- 원시 입력(포트, 호스트 주소, 사용자명, `tmux` 세션명, 단축키 조합, 확장 키 동작)은 경계에서 도메인 타입으로 한 번만 파싱하고 검증한다.
- 터미널 화면의 입력·오버레이·포커스 상태는 `TerminalUiState`와 `TerminalUiReducer`가 단일 소유자로 관리한다.

```text
┌──────────────────────────────────────────────────────────────────────────────┐
│                         ANDROID DEVICE (Terminal App)                        │
│                                                                              │
│  ┌──────────────────────┐   ┌─────────────────────┐   ┌───────────────────┐  │
│  │   ui/ Vault Screens  │   │  ui/ TerminalScreen │   │  ui/ ExtraKeysBar │  │
│  │  • HostsScreen       │   │  • SessionTabStrip  │   │  • Stateless View │  │
│  │  • KeychainScreen    │   │  • Terminal Canvas  │   │  • TMUX / KEYS    │  │
│  │  • SettingsScreen    │   │  • Two-Finger Swipe │   │  • 0-9 / Copy Bar │  │
│  └──────────┬───────────┘   └────▲───────────┬────┘   └─────────┬─────────┘  │
│             │ Domain Models      │ Render    │ Events /         │ Events /   │
│             │                    │           │ Swipe Deltas     │ Chunks     │
│  ┌──────────▼───────────┐   ┌────┴───────────▼──────────────────▼─────────┐  │
│  │  adapter/db & prefs  │   │         domain/ (Pure Kotlin Core)          │  │
│  │  • RoomVaultStore    │   │  • TerminalUiState & TerminalUiReducer      │  │
│  │  • RoomMappers       │   │  • TmuxInputEncoder & KeyChord              │  │
│  │  • DataStorePrefs    │   │  • TwoFingerSwipeClassifier                 │  │
│  │  • Keystore AES-GCM  │   │  • KnownHostVerifier (TOFU + MITM)          │  │
│  └──────────┬───────────┘   │  • SshSessionController & SshSessionManager │  │
│             │ Ports         └────┬──────────────────────────────┬─────────┘  │
│             │                    │ TerminalSink Port            │ Transport  │
│  ┌──────────▼───────────┐   ┌────▼────────────────┐   ┌─────────▼─────────┐  │
│  │ adapter/crypto       │   │ adapter/terminal    │   │ adapter/ssh       │  │
│  │ • BouncyCastle Key   │   │ • TermlibTerminal   │   │ • JschSshTransport│  │
│  │   Gen & Inspection   │   │   Sink (libvterm)   │   │ • SshSessionSvc   │  │
│  └──────────────────────┘   └─────────────────────┘   └─────────┬─────────┘  │
└─────────────────────────────────────────────────────────────────┼────────────┘
                                                                  │
                    Direct Encrypted TCP (SSH2 Port 22)           │
                    Private keys stay in HW Keystore              ▼
┌─────────────────────────────────────────────────────────────────┴────────────┐
│                             REMOTE LINUX SERVER                              │
│  ┌────────────────┐     ┌─────────────────────┐     ┌─────────────────────┐  │
│  │      sshd      │────▶│  PTY (xterm-256)    │────▶│     tmux Server     │  │
│  │ (Auth & Crypto)│◀────│  (Auto-Attach Shell)│◀────│ [0:dev][1:api][2:db]│  │
│  └────────────────┘     └─────────────────────┘     └─────────────────────┘  │
└──────────────────────────────────────────────────────────────────────────────┘
```

### 계층별 동작

1. 도메인 코어(`domain/model`, `domain/input`, `domain/port`, `domain/ssh`)
   `Port`, `HostAddress`, `Username`, `TmuxSessionName`, `TmuxStartup`, `KeyChord`, `ExtraKeyAction`이 잘못된 상태 생성을 타입 수준에서 막는다.
   `TerminalUiReducer`는 바 모드 전환, `ExtraBarOverlay`(`WindowJumpStrip`과 `CopyModeControls`의 상호 배타), `ModifierState`(`OFF`/`ARMED`/`LOCKED`), 외장 키보드 바 표시 규칙을 순수 함수로 처리한다.
   `SshSessionController`는 `SshTransport`와 `TerminalSink` 포트 뒤에서 연결·비밀번호 프롬프트·`KnownHostVerifier` 검증·`80ms` PTY 리사이즈 디바운스·`300ms` `tmux` 자동 연결·`15ms` 매크로 청크 전송·재연결을 제어한다.

2. 터미널 에뮬레이션 어댑터(`adapter/terminal/TermlibTerminalSink.kt`)
   `org.connectbot:termlib:0.0.9`의 `TerminalEmulator`(내부 `libvterm`)를 `TerminalSink` 포트에 연결한다.
   원격 서버의 ANSI/VT 바이트를 파싱해 2차원 문자 격자(`rows × columns`), 대체 화면 버퍼, 최대 `1000줄` 스크롤백을 유지하고 `Terminal` 컴포저블이 Canvas에 그린다.

3. SSH 전송·백그라운드 어댑터(`adapter/ssh/JschSshTransport.kt`, `SshSessionService.kt`)
   `JschSshTransport`는 `mwiede/jsch` 세션·셸 채널(`TERM=xterm-256color`)을 `SshTransport`와 `SshShellConnection` 포트로 감싼다.
   활성 SSH 세션이 1개 이상일 때 `SshSessionService`를 `FOREGROUND_SERVICE_SPECIAL_USE` 유형의 Foreground Service로 실행하고, 상태바 알림에 활성 세션 수와 `Disconnect All` 버튼을 표시한다.
   모든 세션이 닫히면 서비스를 중지한다.

4. 로컬 저장소·암호화 어댑터(`adapter/db/`, `adapter/crypto/`, `adapter/prefs/`)
   `RoomVaultStore`는 Room `HostRow`·`IdentityRow`·`KnownHostRow`·`ExtraKeyRow`를 `RoomMappers`로 도메인 모델로 변환해 노출하며, 도메인 포트(`KnownHostStore`, `CredentialProvider`)를 구현한다.
   개인키, 암호구문, 비밀번호는 `AndroidKeystoreCipher`로 AES-256-GCM 암호화한 뒤 Room에 저장한다.

---

## 3. 기능 범위와 단계

| 단계 | 영역 | 포함 기능 |
| :--- | :--- | :--- |
| Phase 1 (구현 완료) | SSH 코어 | SSH2(비밀번호 및 Ed25519·ECDSA·RSA 개인키 인증), 연결 시 비밀번호 입력 대화상자, Known Hosts 검증(TOFU 및 키 변경 경고), PTY 자동 리사이즈(`80ms` 디바운스), SSH keep-alive(기본 `30초`), 1탭 재연결 |
| Phase 1 (구현 완료) | 터미널 엔진 | `libvterm` 기반 `xterm-256color` 및 24비트 트루컬러 렌더링, UTF-8·CJK 전각 문자 지원, 로컬 스크롤백(최대 `1000줄`), 롱프레스 텍스트 선택 돋보기 및 복사, 내장 다크 테마 6종, 핀치 줌 글꼴 크기 조절(`8~28sp`) |
| Phase 1 (구현 완료) | `tmux` 친화 입력 | 이중 모드 확장 키 바(`TMUX` ↔ `KEYS`), 전역·호스트별 `tmux` 프리픽스(`Ctrl+b`, `Ctrl+x`, `Ctrl+a`, `Ctrl+Space`, 사용자 지정), 윈도우 전환 1탭 매크로, `0~9` 윈도우 직접 이동 줄, 사용자 지정 단축키 추가·토글, 고정·잠금 `Ctrl`/`Alt`, 두 손가락 가로 스와이프, Bluetooth/USB 키보드 자동 감지 및 소프트 키보드 숨김 |
| Phase 1 (구현 완료) | 호스트·키 저장소 | 호스트 CRUD·그룹·검색, 빠른 연결(`user@host[:port]`), 호스트별 `tmux` 자동 연결, Keychain(Ed25519·ECDSA 256·RSA 4096 키 생성, OpenSSH/PEM 파일·붙여넣기 가져오기, 공개키 1탭 복사, 비밀번호 저장), Android Keystore 암호화 |
| Phase 1 (구현 완료) | 멀티 세션 | 상단 SSH 탭 전환, 포커스(전체 화면) 모드, Foreground Service 백그라운드 세션 유지 |
| Phase 2 (예정) | 입력·에뮬레이션 확장 | `tmux` SGR 마우스 클릭·스크롤 전송(상태 표시줄 탭 전환 포함), 번들 Nerd Font, 브래킷 붙여넣기, URL 탭 열기, 터미널 벨 알림, 방향키 드래그 패드, 네트워크 복구 시 자동 재연결, 태블릿 `NavigationRail` |
| Phase 2 (예정) | 생산성·보안 | 스니펫(1탭 저장 명령), 생체 인증 앱 잠금(`BiometricPrompt`), 암호화된 로컬 백업·가져오기 및 `~/.ssh/config` 가져오기 |
| Phase 2 (예정) | 고급 SSH | Jump Host(`ProxyJump`), 포트 포워딩(Local/Remote), 시각적 SFTP 파일 탐색기 |

---

## 4. 기능 명세

### 4.1 호스트 저장소와 빠른 연결
- 호스트 목록 화면(`HostsScreen`)은 다음 기능을 제공한다.
  - 상단 검색창에서 호스트 이름(`label`), 호스트 주소(`address`), 사용자명(`username`), 그룹(`groupName`)으로 목록을 거른다.
  - 최근 접속 시각 내림차순으로 정렬하고 그룹별로 묶어 카드 형태로 보여 준다.
  - 각 카드에는 활성 세션 상태 점, `user@host:port`, `tmux` 자동 연결 배지(`tmux:<세션명>`)를 표시한다.
  - 상단 번개(`⚡`) 버튼으로 호스트를 저장하지 않고 `QuickConnectTarget.parse`를 거쳐 `user@host[:port]` 형식(포트 범위 `1~65535`, 생략 시 `22`)으로 바로 연결한다.
- 호스트 편집 시트(`HostEditorSheet`)에서는 다음 항목을 도메인 타입으로 검증해 저장한다.
  - 표시 이름, `HostAddress`, `Port`(기본 `22`), `Username`, 그룹(선택).
  - `HostAuth`: Keychain의 저장된 인증 정보(`SavedIdentity`)를 고르거나 연결 시 비밀번호 입력(`AskOnConnect`)을 선택한다.
  - `TmuxStartup`:
    - `AutoAttach(sessionName)`: 셸이 열린 뒤 `300ms` 후 `tmux new-session -A -s <세션명>`을 전송한다.
      세션명 기본값은 `main`이며, 영숫자·`.`·`_`·`-` 외 문자는 `_`로 치환해 셸 명령 주입을 막는다.
    - `None`: 일반 로그인 셸만 연다.
    - `CustomCommand(command)`: 비어 있지 않은 사용자 지정 시작 명령을 전송한다.
  - 호스트별 `tmux` 프리픽스 재정의(`KeyChord?`)와 터미널 테마 재정의(선택).

### 4.2 Keychain과 보안
- 키 관리(`KeychainScreen`, `BouncyCastleSshKeyService`)는 다음을 지원한다.
  - 기기 안에서 `Ed25519`(권장 기본값), `ECDSA 256`, `RSA 4096` 키 쌍을 생성한다.
  - `Ed25519` 키는 `mwiede/jsch`가 EdDSA 개인키 내보내기를 지원하지 않으므로 BouncyCastle로 OpenSSH 형식(`-----BEGIN OPENSSH PRIVATE KEY-----`)을 생성한 뒤, `JSch`로 다시 읽어 호환성과 지문을 확인한다.
  - `ECDSA 256`과 `RSA 4096` 키 생성 시 선택적으로 암호구문을 설정할 수 있다.
  - Android 파일 선택기 또는 텍스트 붙여넣기로 기존 OpenSSH·PEM 개인키(암호구문이 걸린 `Ed25519` 포함)를 가져온다.
  - 저장된 키 카드의 복사 버튼으로 OpenSSH 공개키(`ssh-ed25519 ...`)를 클립보드에 복사해 서버의 `~/.ssh/authorized_keys`에 붙여 넣을 수 있다.
  - 여러 호스트에서 재사용할 비밀번호 인증 정보도 함께 저장한다.
- Known Hosts 검증(`KnownHostVerifier`):
  - 처음 접속하는 `host:port`에서는 서버 공개키 알고리즘과 SHA-256 지문을 대화상자에 보여 주고, 사용자가 `Trust & Connect`를 눌러야 `known_hosts` 테이블에 저장하고 연결을 진행한다.
  - **이미 신뢰한 `host:port`에서 다른 공개키가 내려오면 중간자 공격(MITM) 경고 대화상자를 띄워 기존 지문과 새 지문을 함께 보여 주고, 사용자가 `Replace Trusted Key`로 명시 승인하지 않는 한 연결을 차단한다.**
- 저장소 암호화(`AndroidKeystoreCipher`):
  - **모든 개인키, 암호구문, 비밀번호는 Android Keystore에 보관한 AES-256-GCM 256비트 키로 암호화해 Room에 저장한다.**
  - 암호화할 때마다 고유한 IV를 생성해 함께 보관한다.
- 생체 인증 잠금(`BiometricAuthHelper`, `AppLockPolicy`):
  - 설정에서 `Biometric App Lock`을 켜면 활성화 직전에 `BiometricPrompt`로 본인 확인을 거치고, 이후 앱 시작 또는 백그라운드 `10초` 경과 후 복귀 시 지문·얼굴·기기 잠금(PIN/패턴)을 요구한다.
  - 생체 인증 잠금이 켜져 있는 동안 `FLAG_SECURE`를 적용해 최근 앱 목록 미리보기에 터미널 화면이 노출되지 않도록 막는다.

### 4.3 SSH 세션 생명주기와 멀티 탭
- 멀티 탭(`SessionTabStrip`, `SshSessionManager`):
  - 터미널 상단 탭 바에 열린 세션(`Connecting`=노랑, `Connected`=초록, `Disconnected`=빨강)을 나열한다.
  - 탭을 눌러 즉시 전환하고, `×`를 눌러 세션을 종료한다.
  - 저장된 호스트를 다시 선택하면 이미 열려 있는 탭으로 이동하며, 끊긴 상태였다면 자동으로 재연결한다.
- 백그라운드 유지(`SshSessionService`):
  - 활성 세션이 1개 이상이면 `FOREGROUND_SERVICE_SPECIAL_USE` 유형의 Foreground Service를 실행해 앱 전환이나 화면 잠금 뒤에도 SSH 소켓이 유지되도록 한다.
  - 상태바 알림을 탭하면 `TerminalScreen`으로 돌아오며, `Disconnect All` 액션으로 모든 세션을 한 번에 닫는다.
- 연결 유지와 재연결(`SshSessionController`, `JschSshTransport`):
  - SSH 연결 타임아웃은 `15초`, 셸 채널 타임아웃은 `10초`, 기본 keep-alive 간격은 `30초`(최대 3회 응답 없으면 연결 종료)다.
  - 연결이 끊기면 마지막 터미널 화면을 유지한 채 상단에 `Disconnected` 배너와 `Reconnect` 버튼을 띄운다.
  - `Reconnect`를 누르면 SSH를 다시 연결하고 호스트의 `tmux` 자동 연결 명령을 다시 실행한다.
  - `NetworkReconnectObserver`가 `ConnectivityManager`로 Wi-Fi ↔ 5G 전환 및 네트워크 복구를 감지하면 사용자가 직접 취소하지 않은 끊어진 세션을 자동으로 재연결한다(설정에서 켜고 끌 수 있음).

### 4.4 터미널 에뮬레이션과 모양
- 에뮬레이션(`org.connectbot:termlib:0.3.15`):
  - `libvterm`을 통해 `xterm-256color`, 24비트 트루컬러, 커스텀 박스 드로잉, 대체 화면 버퍼, UTF-8 및 한글/CJK 전각 문자를 렌더링한다.
  - `autoDetectUrls = true`와 `onHyperlinkClick`으로 터미널 출력의 `http://`/`https://` 링크를 탭해 브라우저로 바로 열 수 있다.
  - 로컬 스크롤백 버퍼는 최대 `1000줄`을 유지한다.
- 복사·붙여넣기(`PasteEncoder`):
  - 터미널 화면을 길게 누르면 돋보기와 선택 핸들이 열려 텍스트를 선택하고 복사할 수 있다.
  - 터미널 상단 탭 바의 붙여넣기 버튼은 개행을 `\r`로 정규화해 전송하며, 원격 앱이 브래킷 붙여넣기(`?2004h`)를 켠 상태라면 클립보드 내부의 종료 시퀀스를 제거한 뒤 `\u001B[200~...\u001B[201~`로 감싸 전송한다.
- 테마와 글꼴(`TerminalThemes`, `TerminalFontLoader`):
  - `Catppuccin Mocha`(기본값), `Tokyo Night`, `Dracula`, `Gruvbox Dark`, `One Dark`, `OLED Black` 6종을 제공한다.
  - 번들 Nerd Font(`JetBrainsMono Nerd Font Mono` 기본값, `MesloLGS Nerd Font Mono`)와 `System Mono` 중 선택할 수 있으며, 설정(`9~24sp` 슬라이더, 기본 `13sp`) 또는 핀치 줌(`8~28sp`)으로 크기를 조절한다.
- 명령 스니펫(`CommandSnippet`, `SnippetsBottomSheet`):
  - 자주 쓰는 셸 명령을 이름·태그·즉시 실행 여부와 함께 Room(`snippets` 테이블, v2→v3 무손실 마이그레이션)에 저장한다.
  - 터미널 상단 탭 바의 `</>` 버튼으로 하단 시트를 열어 태그/검색으로 필터링한 뒤 1탭 실행 또는 엔터 없이 삽입할 수 있다.

### 4.5 `tmux` 친화 입력 UX

#### A. 설정 가능한 `tmux` 프리픽스
- 전역 설정(및 호스트별 재정의)에서 `KeyChord` 프리픽스를 고를 수 있다.
  - 기본 프리셋: `CTRL+B`(기본값), `CTRL+A`, `CTRL+X`, `CTRL+SPACE`.
  - 사용자 지정 입력창에 임의의 `CTRL+<키>` 또는 `ALT+<키>` 표기를 입력해 적용할 수 있다.
- 모든 `tmux` 매크로 버튼은 `TmuxInputEncoder`로 현재 활성 프리픽스 바이트와 동작 키 바이트를 생성해 `tmuxMacroDelayMs`(기본 `15ms`) 간격으로 전송한다.

#### B. 통합 단축키 바(`ExtraKeysBar` + `TerminalUiReducer`)
소프트 키보드 바로 위에 높이 `44dp`의 단일 가로 스크롤 단축키 바를 배치한다.
`tmux` 단축키와 일반 편집·방향키를 별도 모드로 나누지 않고 하나의 정렬 가능한 목록으로 통합해 모드 전환 없이 바로 누를 수 있게 한다.
`ExtraKeysBar`는 자체 상태를 갖지 않으며 모든 전이를 `TerminalUiReducer`에 위임한다.
오버레이(`WindowJumpStrip`, `CopyModeControls`)는 `ExtraBarOverlay` sealed 타입으로 한 번에 하나만 열릴 수 있다.

| 구역 | 기본 키와 동작 |
| :--- | :--- |
| 고정 수정자 | `Ctrl`, `Alt`(한 번 탭하면 `ARMED`로 1회 적용 후 해제, 두 번 탭하면 `LOCKED`로 다시 탭할 때까지 유지) |
| 핵심 편집·방향키(기본 앞쪽 배치) | `Esc`, `Tab`, `^B`(활성 `tmux` 프리픽스), `^W`, `^C`, `←`, `↓`, `↑`, `→` |
| `tmux` 윈도우 조작 | `Win ◀`(`<Prefix> p`), `Win ▶`(`<Prefix> n`), `Wins`(`<Prefix> w`), `#`(`0~9` 번호 이동 줄), `Win +`(`<Prefix> c`), `Scroll`(`<Prefix> [`, 보조 바 표시) |
| 보조 특수키·패인 조작(스크롤 노출) | `^D`, `/`, `-`, `\|`, `~`, `Home`, `End`, `PgUp`, `PgDn`, `Detach`, `Zoom`, `Split \|`, `Split —`, `Last ⇄`, `Rename` |
| 빠른 편집 | 오른쪽 끝 `✎` 버튼(SSH 세션을 유지한 채 설정의 단축키 편집기로 이동) |

#### C. 사용자 지정 단축키
- 설정 화면의 `Keyboard Shortcuts`에서 키보드 위 바의 실시간 미리보기를 확인하며 `Ctrl`/`Alt` 수정자까지 포함한 단일 단축키 목록을 직접 관리한다.
- 모든 버튼(기본 버튼 포함)을 `≡` 핸들 드래그로 순서 변경(`ExtraKeyListEditor.move`), `✎` 버튼으로 라벨·동작 제자리 편집, 스위치로 표시 토글, 삭제 및 기본값 초기화할 수 있다.
- 단축키 추가·편집 대화상자에는 `Ctrl`, `Alt`, `^B`, `^W`, `^C`, `^D`, `^L`, `^R`, `^Z`, `Esc`, `Tab`, `←`, `↓`, `↑`, `→`, `Home`, `End`, `PgUp`, `PgDn` 원탭 프리셋을 제공한다.
- 추가·편집 버튼은 다음 `ExtraKeyAction` 유형을 지원한다.
  1. `ModifierCtrl` / `ModifierAlt`: 1회 적용(`ARMED`)·두 번 탭 잠금(`LOCKED`)을 지원하는 `Ctrl`/`Alt` 수정자 버튼.
  2. `Chord(chord)`: `CTRL+W`, `ALT+N`, `LEFT`, `ESC` 같은 조합·특수 키 전송.
  3. `TmuxMacro(key)`: 활성 `<Prefix>` 뒤에 지정한 키 전송(예: `r`, `|`, `-`).
  4. `LiteralText(text)`: 일반 문자열 전송(`\n`은 캐리지 리턴 `\r`로 변환).
  5. `TmuxPrefix` / `WindowJumpPicker`: 활성 프리픽스 전송 또는 `0~9` 번호 이동 줄 열기.

#### D. 터치 제스처
1. 두 손가락 가로 스와이프(`TwoFingerSwipeClassifier`, 기본값: `tmux` 윈도우 전환)
   두 손가락이 같은 가로 방향으로 `72dp`를 초과해 이동하고 수평 이동 거리가 수직 이동 거리의 `1.8배`를 넘을 때만 발동해 핀치 줌과 구분한다.
   왼쪽 스와이프는 다음 윈도우(`<Prefix> n`), 오른쪽 스와이프는 이전 윈도우(`<Prefix> p`)를 보내며, 설정에서 SSH 탭 전환 또는 비활성화로 바꿀 수 있다.
2. 핀치 줌
   `termlib`의 핀치 제스처로 글꼴 크기(`8~28sp`)를 조절하고, 변경된 행·열 크기를 원격 PTY에 반영한다.
3. 탭 커서 이동 및 마우스 보고(`TerminalMouseTracker`, `TerminalTouchRouter`, 설정에서 켜고 끄기 가능)
   원격 앱(`tmux` `set -g mouse on`, `vim` `set mouse=a`, `htop` 등)이 DEC 마우스 모드(`?1000`/`?1002`/`?1003`/`?1006`)를 켜면 탭을 SGR(또는 X10) 마우스 클릭으로 전송하고, 대체 화면에서의 한 손가락 세로 드래그를 마우스 휠로 전송한다.
   마우스 모드가 꺼진 일반 셸에서는 현재 커서 줄을 탭했을 때 차이만큼 `←`/`→` 방향키를 보내 커서를 옮기며, 다른 줄을 탭할 때는 키보드 포커스만 유지한다.
4. 세로 스크롤과 텍스트 선택
   일반 셸 화면의 한 손가락 세로 드래그는 `termlib`의 로컬 스크롤백(최대 `1000줄`)을 이동하고, `500ms` 이상 길게 누르면 돋보기 선택 모드가 열린다.

#### E. Bluetooth/USB 외장 키보드 지원
- 자동 감지: Android `Configuration.keyboard`와 `Configuration.hardKeyboardHidden`으로 물리 키보드 연결 여부를 판별한다.
- 직접 키 전달: `termlib`의 `KeyboardHandler`가 물리 `Ctrl`, `Alt`, `Shift`, `Esc`, `Tab`, 방향키, 기능키 이벤트를 `libvterm`으로 직접 전달한다.
- 소프트 키보드 및 바 동작:
  - 외장 키보드가 연결되면 `TerminalUiState.shouldShowSoftKeyboard`가 소프트 키보드를 자동으로 숨긴다.
  - 상단 탭 바의 키보드 아이콘으로 필요 시 확장 키 바를 수동으로 켜고 끌 수 있다.
  - 외장 키보드 연결 시 확장 키 바 동작은 설정에서 `Auto-Hide`(기본값) 또는 `Always Show` 중 선택한다.
- 제약: `Alt+Tab`이나 `Meta` 같은 Android 시스템 단축키는 OS가 앱보다 먼저 가로채므로 앱에서 재정의할 수 없다.

#### F. 소프트 키보드 IME 조합 처리(`TerminalImeInputView` + `ImeCompositionEngine`)
- `termlib 0.0.9` 내장 `ImeInputView`는 `setComposingText`와 `finishComposingText`를 구현하지 않아 삼성 키보드 한글·예측 조합 중 스페이스 입력 시 마지막 조합 글자가 누락되는 문제가 있다.
- 이를 해결하기 위해 `Terminal`에는 `showSoftKeyboard = false`를 넘기고 전용 `TerminalImeInputView`가 `ImeCompositionEngine`으로 조합 버퍼를 관리한다.
- 조합 중인 글자는 단축키 바 바로 위 `IME` 미리보기에 실시간 표시되며, `finishComposingText`, `commitText`, `Space`/`Enter` 키 이벤트, 또는 단축키 바 버튼 탭 직전에 누락 없이 UTF-8 바이트로 전송된다.

### 4.6 Phase 2 예정 기능
- SFTP 파일 탐색기: 기존 호스트 SSH 설정을 재사용해 원격 디렉터리를 탐색하고 Android 파일 선택기로 업로드·다운로드한다.
- Jump Host(`ProxyJump`)와 포트 포워딩: 별도 도메인 모델과 마이그레이션을 추가해 Phase 2에서 터널링을 연결한다.

---

## 5. 화면 구성

### 내비게이션
- 하단 `NavigationBar`에 `Hosts`, `Keychain`, `Settings` 3개 탭을 두며, 가로 폭 `600dp` 이상(폴더블 펼침·태블릿)에서는 좌측 `NavigationRail`로 자동 전환한다.
- `Terminal` 화면에 들어가면 내비게이션 바를 숨겨 세로 화면을 최대한 확보한다.

### 터미널 화면 배치(세로 기준)

```text
┌────────────────────────────────────────────────────────┐
│ [←] [● dev-server ×] [● home-lab ×] [+]  [📋] [⌨] [⛶] │  ← SessionTabStrip (포커스 모드에서 숨김)
├────────────────────────────────────────────────────────┤
│                                                        │
│  user@dev-server:~/app$ ./gradlew test                 │
│  > Task :app:testDebugUnitTest                         │
│  BUILD SUCCESSFUL in 4s                                │
│                                                        │  ← Terminal (termlib Canvas)
│  user@dev-server:~/app$ git status                     │    (두 손가락 스와이프 = 이전/다음 윈도우,
│  On branch feat/auth                                   │     핀치 줌, 롱프레스 선택 복사)
│  Changes not staged for commit:                        │
│    modified: app/src/main/AuthRepo.kt                  │
│                                                        │
│  [0] 0:build*  1:api  2:logs  3:db   dev-server 11:40  │  ← tmux 상태 표시줄
├────────────────────────────────────────────────────────┤
│ [Ctrl] [Alt] [Esc] [Tab] [^B] [^W] [^C] [←] [↓] [↑] [→]│  ← ExtraKeysBar (통합 단축키 바)
├────────────────────────────────────────────────────────┤
│  q  w  e  r  t  y  u  i  o  p                          │
│   a  s  d  f  g  h  j  k  l                            │  ← Android 소프트 키보드
│  ⇧  z  x  c  v  b  n  m  ⌫                             │    (외장 키보드 연결 시 자동 숨김)
└────────────────────────────────────────────────────────┘
```

- `#` 버튼을 누르면 바 바로 위에 `WIN 0 1 2 3 4 5 6 7 8 9 ✕` 줄이 펼쳐진다.
- `Scroll` 버튼을 누르면 바 위에 `PgUp`, `PgDn`, `Exit (q)` 보조 바가 나타난다.
- 우측 상단 전체 화면(`⛶`) 버튼을 누르면 상단 탭 바를 숨기고 우측 상단에 작은 복귀 버튼만 남긴다.

---

## 6. 도메인 모델(`domain/model/`)과 저장소 경계(`adapter/db/`)

도메인 모델은 불변식을 생성 시점에 강제하며, Room 행(`HostRow`, `IdentityRow`, `KnownHostRow`, `ExtraKeyRow`)과의 변환은 `RoomMappers`에만 둔다.

```kotlin
HostProfile(
    id: String,
    label: String,
    address: HostAddress,          // 비어 있지 않은 호스트/IP
    port: Port = Port.DEFAULT,     // 1..65535 범위 보장
    username: Username,            // 비어 있지 않은 사용자명
    groupName: String?,
    auth: HostAuth,                // AskOnConnect | SavedIdentity(identityId)
    tmuxStartup: TmuxStartup,      // None | AutoAttach(TmuxSessionName) | CustomCommand(command)
    tmuxPrefixOverride: KeyChord?, // 검증된 단축키 조합
    themeId: String?,
    lastConnectedAt: Long?,
)

IdentitySummary(
    id: String,
    label: String,
    kind: AuthKind,                // PASSWORD | SSH_KEY
    keyAlgorithm: String?,
    publicKey: String?,            // 복사용 OpenSSH 공개키 평문
    fingerprint: String?,
    createdAt: Long,
)

KnownHostRecord(
    hostPortKey: String,           // "hostname:port"
    keyAlgorithm: String,
    fingerprintSha256: String,
    publicKeyBase64: String,
    trustedAt: Long,
)

ExtraKeyButton(
    id: String,
    label: String,
    action: ExtraKeyAction,        // TmuxPrefix | TmuxMacro(KeyChord) | WindowJumpPicker | Chord(KeyChord) | LiteralText(String)
    orderIndex: Int,
    enabled: Boolean,
)
```

---

## 7. 기술 스택과 Android 구현 세부사항

| 계층 | 선택 기술 | 선택 이유 |
| :--- | :--- | :--- |
| 언어 | Kotlin 2.4.21 + Coroutines & StateFlow | SSH 비동기 스트림 I/O와 순수 도메인 상태 관리를 일관되게 처리한다. |
| UI | Jetpack Compose (`2026.11.01`) + Material 3 | 다크 테마 UI, `imePadding()` 연동, 상태 없는 확장 키 바 구현이 간결하다. |
| 터미널 에뮬레이션 | `org.connectbot:termlib:0.3.15` | 네이티브 `libvterm` 기반 Compose `Terminal` 컴포저블, 핀치 줌, URL 탭 열기, 선택 돋보기, 물리 키보드 `KeyEvent`, `ModifierManager`를 제공한다. |
| SSH 엔진 | `com.github.mwiede:jsch:2.28.8` + `org.bouncycastle:bcprov-jdk18on:1.79` | API 26~37 전 구간에서 Ed25519와 최신 암호화 스위트, PTY 리사이즈, 향후 SFTP·포트 포워딩을 지원한다. |
| 로컬 저장소 | Room 2.7.0(SQLite, KSP 2.3.15) + DataStore 1.1.3 | 구조화된 호스트·키·스니펫 저장소와 타입 안전한 환경 설정을 어댑터 경계 뒤에 격리한다. |
| 보안 | Android Keystore(`AES/GCM/NoPadding`) + BiometricPrompt | 개인키·암호구문·비밀번호를 하드웨어 기반 키로 암호화하고 선택적 생체 잠금을 제공한다. |
| 백그라운드 유지 | Foreground Service(`FOREGROUND_SERVICE_SPECIAL_USE`) | Android 15+ `dataSync` 누적 제한을 피하면서 대화형 SSH 세션을 유지한다. |
| 의존성 주입 | 수동 `AppContainer` | 별도 DI 코드 생성 부담 없이 도메인 포트와 어댑터를 한 곳에서 조립한다. |
| 경계 검사 | `scripts/verify_architecture.py` | `domain/` 순수성, `ui/` 격리, `SPEC.md` 문체 규칙을 재실행 가능하게 강제한다. |
| SDK 설정 | `minSdk = 26`, `targetSdk = 36`, `compileSdk = 37.1` (AGP 9.5.3 / Gradle 9.9.3) | 최신 Android 및 `termlib 0.3.15`(`core-ktx 1.19.1`)와 완전히 호환한다. |

### Android 구현 시 지킬 규칙
1. BouncyCastle 프로바이더 교체(`TerminalApp.kt`)
   Android가 기본으로 넣은 축소판 BouncyCastle에는 Ed25519 지원이 빠져 있으므로 앱 시작 시 기존 `BC` 프로바이더를 제거하고 `bcprov-jdk18on`을 등록한다.
2. IME 인셋과 PTY 크기 동기화(`MainActivity.kt`, `TerminalScreen.kt`, `SshSessionController.kt`)
   `enableEdgeToEdge`와 `safeDrawingPadding()`으로 상태바·내비게이션 바·가로 카메라 컷아웃·소프트 키보드를 모두 피하면서 확장 키 바가 소프트 키보드 위에 틈 없이 붙도록 하고, 뷰포트 크기 변화는 `80ms` 디바운스 후 `SshShellConnection.resizePty`로 전달한다.
3. 메인 스레드 비차단(`SshSessionController.kt`, `JschSshTransport.kt`)
   SSH 핸드셰이크, Known Hosts 조회, 소켓 읽기·쓰기는 모두 `Dispatchers.IO`에서 수행하며, 송신 바이트는 `Channel<OutboundWrite>`를 통해 순차 전송한다.
4. 액티비티 재생성 방지(`AndroidManifest.xml`)
   `MainActivity`에 `resizeableActivity="true"`와 `configChanges="keyboard|keyboardHidden|navigation|orientation|screenSize|screenLayout|smallestScreenSize|density|uiMode|fontScale"`를 지정해 폴더블 접힘·펼침, 화면 회전, 외장 키보드 연결 시 터미널 입력 포커스와 UI 상태가 초기화되지 않게 한다.

---

## 8. 검증 기준

### Phase 1 자동 검증(통과 완료)
- [x] 아키텍처 경계 및 문서 규약: `python3 scripts/verify_architecture.py`가 `domain/`·`ui/` 경계 위반 0건과 `SPEC.md` 규약 통과를 확인한다.
- [x] 도메인 모델·파서 불변식(`DomainModelTest`): 포트 범위(`1~65535`), 빠른 연결 파싱, `tmux` 세션명 특수문자 치환, `TmuxStartup`, `KeyChord` 인코딩·포맷, `TerminalSize` 최소 PTY 클램핑을 검증한다.
- [x] 입력 인코더·UI 상태 머신·스와이프·터치 라우터(`TerminalInputDomainTest`, `ExtraKeyListEditorTest`, `TerminalTouchDomainTest`): 동적 `tmux` 프리픽스 매크로, 단축키 편집·정렬, 상호 배타적 오버레이 전이, `ARMED`/`LOCKED` 수정자 전이, 핀치 줌과 두 손가락 스와이프 구분, DEC 마우스 모드 파싱과 탭 커서·SGR 클릭·휠 변환을 검증한다.
- [x] SSH 세션 코어·Known Hosts·멀티 탭(`SshDomainTest`): TOFU 거부/신뢰, 일치 키 무프롬프트 통과, MITM 차단/교체, `300ms` `tmux` 자동 연결, `80ms` PTY 리사이즈 디바운스, 비밀번호 프롬프트 취소, 멀티 탭 중복 방지·순환·종료 카운트를 검증한다.
- [x] 키 생성·DB 경계 매퍼(`BouncyCastleSshKeyServiceTest`, `RoomMappersTest`): OpenSSH Ed25519·암호구문 ECDSA 라운드트립과 `HostProfile`·기본 `ExtraKeyButton`의 Room 왕복 변환을 검증한다.

### Phase 1 실기기 확인 항목
- [ ] 실기기 동적 PTY 리플로우: 키보드 열기·닫기, 화면 회전, 핀치 줌 시 원격 `tput cols`/`tput lines`가 갱신되고 `tmux` 화면이 깨지지 않는다.
- [ ] 실기기 Bluetooth/USB 외장 키보드: 물리 키보드 연결 시 소프트 키보드가 자동으로 숨고 `Ctrl+b`, `Ctrl+x`, `Ctrl+c`, `Esc`, `Tab`, 방향키가 바로 전달된다.
- [ ] 실기기 백그라운드 유지 및 재연결: 다른 앱으로 전환했다가 돌아와도 세션이 유지되며, Wi-Fi ↔ 모바일 데이터 전환으로 끊긴 뒤 `Reconnect` 1탭으로 원격 `tmux` 세션에 복귀한다.
- [ ] 실기기 저장소 암호화: Room 데이터베이스 파일에 평문 비밀번호나 개인키가 남지 않는다.
- [ ] 실기기 터치 커서 이동 및 `tmux` 마우스 모드: 일반 셸에서 현재 줄을 탭해 커서를 이동하고, `tmux` `set -g mouse on`에서 상태바 윈도우 탭 클릭·패인 포커스·한 손가락 세로 스크롤이 동작한다.
