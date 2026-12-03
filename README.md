# Terminal (Android)

Android 기기에서 원격 Linux·macOS 서버의 `tmux` 윈도우를 터치스크린과 외장 키보드로 빠르게 전환하며 작업하는 개인용 SSH 터미널 앱입니다.
클라우드 계정 없이 호스트·키체인·스니펫을 기기 내부에만 보관하며, **개인키·암호구문·비밀번호는 Android Keystore(AES-256-GCM)로 암호화해 저장합니다.**

## 구성 요약

```text
ui/ (Compose 화면 · 단축키 바 · 스니펫 시트)
  --> domain/ (도메인 모델 · 입력/터치 라우터 · UI 리듀서 · Known Hosts 검증 · SSH 세션 제어)
        --> adapter/ (Room · DataStore · Keystore/Biometric · BouncyCastle · JSch · termlib · Foreground Service)
              --> 원격 sshd / PTY / tmux
```

- 에이전트 작업 지침과 영역별 진입점은 [AGENTS.md](AGENTS.md)에서 확인할 수 있습니다.
- 계층 간 의존성 경계와 문서 규약은 [scripts/verify_architecture.py](scripts/verify_architecture.py)로 검사합니다.

## 주요 기능

- 비밀번호와 개인키(Ed25519·ECDSA 256·RSA 4096 생성 및 OpenSSH/PEM 가져오기)로 SSH2 서버에 연결합니다.
- 처음 접속하는 서버의 SHA-256 공개키 지문을 확인해 저장하고, 저장된 지문과 다른 키가 내려오면 중간자 공격 경고로 연결을 막습니다.
- 호스트별 `tmux` 자동 연결(`tmux new-session -A -s <세션명>`), 멀티 세션 탭 전환, Foreground Service 백그라운드 유지, Wi-Fi ↔ 5G 전환 시 자동 재연결을 지원합니다.
- 소프트 키보드 위에 `Ctrl`/`Alt`, 방향키, `tmux` 윈도우 전환·`0~9` 번호 이동을 통합한 단축키 바를 두고 드래그로 순서를 바꾸거나 버튼 동작을 편집할 수 있습니다.
- 터치 커서 이동, SGR/X10 마우스 보고, 터미널 출력 URL 탭 열기, 브래킷 붙여넣기(`?2004`), 삼성 키보드 한글·예측 IME 조합 입력을 지원합니다.
- 자주 쓰는 명령을 스니펫으로 저장해 터미널 하단 시트에서 바로 실행하거나 삽입하고, 번들 Nerd Font(`JetBrainsMono NF`, `MesloLGS NF`)와 다크 테마 6종을 고를 수 있습니다.
- 선택적으로 생체 인증 앱 잠금(`BiometricPrompt` + `FLAG_SECURE`)을 켜서 호스트와 키체인을 보호합니다.

## 빌드·검증·설치

JDK 21과 Android SDK(`compileSdk = 37.1`, `targetSdk = 36`, `minSdk = 26`) 환경에서 실행합니다.
세부 라이브러리와 플러그인 버전은 [gradle/libs.versions.toml](gradle/libs.versions.toml)에서 관리합니다.

```bash
# 1. 아키텍처 경계 및 문서 규약 검사
python3 scripts/verify_architecture.py

# 2. 단위 테스트 실행 및 디버그 APK 빌드
./gradlew :app:testDebugUnitTest :app:assembleDebug

# 3. USB 디버깅이 켜진 Android 기기에 설치
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
