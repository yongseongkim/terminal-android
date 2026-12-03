# Terminal (Android)

Android 기기에서 원격 Linux·macOS 서버의 `tmux` 윈도우를 빠르게 전환하며 작업하기 위한 개인용 SSH 터미널 앱입니다.
클라우드 계정 없이 호스트와 SSH 키를 Android Keystore(AES-256-GCM)로 기기 내부에 암호화해 보관합니다.

## 구성 요약

```text
ui/ (Compose 화면·상태 없는 확장 키 바)
  --> domain/ (순수 Kotlin 모델·입력 인코더·UI 리듀서·Known Hosts 검증·SSH 세션 제어)
        --> adapter/ (Room·DataStore·Android Keystore·BouncyCastle·mwiede/jsch·termlib·Foreground Service)
              --> 원격 sshd / PTY / tmux
```

- 상세 기능 명세와 검증 기준은 [SPEC.md](SPEC.md)에서 확인할 수 있습니다.
- 계층 간 의존성 경계와 문서 규약은 [scripts/verify_architecture.py](scripts/verify_architecture.py)로 검사합니다.

## 주요 기능

- SSH2 연결(비밀번호, Ed25519·ECDSA 256·RSA 4096 개인키 생성 및 OpenSSH/PEM 가져오기)
- Known Hosts SHA-256 지문 검증(TOFU 신뢰 및 키 변경 시 MITM 경고 차단)
- 통합 키보드 단축키 바(`Ctrl`/`Alt`, `Esc`, `Tab`, `^B`, `^W`, `^C`, 방향키, `tmux` 윈도우 전환·`0~9` 번호 이동, 드래그 순서 변경·프리셋 편집)
- 터치 커서 이동, SGR/X10 마우스 보고, 브래킷 붙여넣기(`?2004`), 삼성 키보드 한글·예측 IME 조합 버퍼 처리
- 명령 스니펫(태그 필터·하단 시트 1탭 실행/삽입), 번들 Nerd Font(`JetBrainsMono NF`, `MesloLGS NF`) 선택
- 생체 인증 앱 잠금(`BiometricPrompt` + `FLAG_SECURE`), Wi-Fi ↔ 5G 전환 시 끊어진 세션 자동 재연결
- 호스트별 `tmux` 자동 연결(`tmux new-session -A -s <세션명>`), 멀티 탭 전환, Foreground Service 백그라운드 세션 유지

## 빌드·검증·설치

JDK 21과 Android SDK(`compileSdk = 37.1`, `targetSdk = 36`, `minSdk = 26`, AGP `9.5.3`, Kotlin `2.4.21`) 환경에서 실행합니다.

```bash
# 1. 아키텍처 경계 및 SPEC 문서 규약 검사
python3 scripts/verify_architecture.py

# 2. 단위 테스트 실행 및 디버그 APK 빌드
./gradlew :app:testDebugUnitTest :app:assembleDebug

# 3. USB 디버깅이 켜진 Android 기기에 설치
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
