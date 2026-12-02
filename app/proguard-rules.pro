# 릴리스 빌드에서 난독화를 켤 때 JSch, BouncyCastle, termlib의 리플렉션·JNI 진입점이 제거되지 않도록 보존한다.
-keep class com.jcraft.jsch.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class org.connectbot.terminal.** { *; }
