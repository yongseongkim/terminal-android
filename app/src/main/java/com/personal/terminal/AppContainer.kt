package com.personal.terminal

import android.content.Context
import com.personal.terminal.adapter.crypto.AndroidKeystoreCipher
import com.personal.terminal.adapter.db.RoomVaultStore
import com.personal.terminal.adapter.db.TerminalDatabase
import com.personal.terminal.adapter.prefs.DataStorePreferences
import com.personal.terminal.adapter.ssh.JschSshTransport
import com.personal.terminal.adapter.ssh.NetworkReconnectObserver
import com.personal.terminal.adapter.ssh.SshSessionService
import com.personal.terminal.adapter.terminal.TermlibTerminalSink
import com.personal.terminal.domain.port.TerminalSinkFactory
import com.personal.terminal.domain.ssh.KnownHostVerifier
import com.personal.terminal.domain.ssh.SshSessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first

class AppContainer(context: Context, appScope: CoroutineScope) {
    private val appContext = context.applicationContext

    private val database: TerminalDatabase = TerminalDatabase.create(appContext)
    private val cipher = AndroidKeystoreCipher()
    private val sshTransport = JschSshTransport()

    val preferences = DataStorePreferences(appContext)

    val vaultStore = RoomVaultStore(
        hostDao = database.hostDao(),
        identityDao = database.identityDao(),
        knownHostDao = database.knownHostDao(),
        extraKeyDao = database.extraKeyDao(),
        snippetDao = database.snippetDao(),
        cipher = cipher,
    )

    private val knownHostVerifier = KnownHostVerifier(vaultStore)

    val sessionManager = SshSessionManager(
        transport = sshTransport,
        sinkFactory = TerminalSinkFactory { themeId -> TermlibTerminalSink(themeId) },
        credentialProvider = vaultStore,
        knownHostVerifier = knownHostVerifier,
    ).apply {
        onSessionCountChanged = { count ->
            SshSessionService.syncServiceState(appContext, count)
        }
    }

    val networkReconnectObserver = NetworkReconnectObserver(
        context = appContext,
        sessionManager = sessionManager,
        isAutoReconnectEnabled = { preferences.settingsFlow.first().autoReconnectOnNetworkChange },
        scope = appScope,
    )
}
