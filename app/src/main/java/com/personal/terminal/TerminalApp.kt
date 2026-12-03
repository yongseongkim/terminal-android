package com.personal.terminal

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

class TerminalApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        registerBouncyCastle()
        container = AppContainer(this, appScope)
        container.networkReconnectObserver.start()
        appScope.launch {
            container.vaultStore.ensureDefaultsSeeded()
        }
    }

    private fun registerBouncyCastle() {
        // Android 기본 BouncyCastle 프로바이더는 Ed25519 등 최신 알고리즘이 빠져 있어 bcprov-jdk18on으로 교체한다.
        val existing = Security.getProvider(BouncyCastleProvider.PROVIDER_NAME)
        if (existing != null) {
            Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
        }
        Security.addProvider(BouncyCastleProvider())
    }
}
