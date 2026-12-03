package com.personal.terminal.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.personal.terminal.AppContainer
import com.personal.terminal.domain.model.TerminalSettings
import com.personal.terminal.ui.hosts.HostsScreen
import com.personal.terminal.ui.keychain.KeychainScreen
import com.personal.terminal.ui.settings.SettingsScreen
import com.personal.terminal.ui.terminal.TerminalScreen
import kotlinx.coroutines.launch

private object Routes {
    const val HOSTS = "hosts"
    const val KEYCHAIN = "keychain"
    const val SETTINGS = "settings"
    const val TERMINAL = "terminal"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val bottomTabs = listOf(
    BottomTab(Routes.HOSTS, "Hosts", Icons.Default.Dns),
    BottomTab(Routes.KEYCHAIN, "Keychain", Icons.Default.Key),
    BottomTab(Routes.SETTINGS, "Settings", Icons.Default.Settings),
)

@Composable
fun TerminalRoot(
    container: AppContainer,
    openTerminalTrigger: Int,
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    val hosts by container.vaultStore.hosts.collectAsState(initial = emptyList())
    val identities by container.vaultStore.identities.collectAsState(initial = emptyList())
    val knownHosts by container.vaultStore.knownHosts.collectAsState(initial = emptyList())
    val extraKeys by container.vaultStore.extraKeys.collectAsState(initial = emptyList())
    val snippets by container.vaultStore.snippets.collectAsState(initial = emptyList())
    val settings by container.preferences.settingsFlow.collectAsState(initial = TerminalSettings())

    val sessions by container.sessionManager.sessions.collectAsState()
    val activeSessionId by container.sessionManager.activeSessionId.collectAsState()

    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route
    val showNav = currentRoute != Routes.TERMINAL
    val useNavigationRail = LocalConfiguration.current.screenWidthDp >= 600

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(Routes.HOSTS) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(openTerminalTrigger) {
        if (openTerminalTrigger > 0 && sessions.isNotEmpty()) {
            navController.navigate(Routes.TERMINAL) {
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (showNav && !useNavigationRail) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { navigateToTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (showNav && !useNavigationRail) {
                        Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (showNav && useNavigationRail) {
                NavigationRail {
                    bottomTabs.forEach { tab ->
                        NavigationRailItem(
                            selected = currentRoute == tab.route,
                            onClick = { navigateToTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOSTS,
            ) {
                composable(Routes.HOSTS) {
                    HostsScreen(
                        hosts = hosts,
                        identities = identities,
                        activeHostIds = sessions.map { it.host.id }.toSet(),
                        activeSessionCount = sessions.size,
                        onConnectHost = { host ->
                            container.sessionManager.openOrFocusHost(
                                host = host,
                                isSavedHost = true,
                                settings = settings,
                            )
                            navController.navigate(Routes.TERMINAL) {
                                launchSingleTop = true
                            }
                        },
                        onQuickConnect = { target, tmuxAttach ->
                            container.sessionManager.openOrFocusHost(
                                host = target.toEphemeralHost(tmuxAttach),
                                isSavedHost = false,
                                settings = settings,
                                forceNewTab = true,
                            )
                            navController.navigate(Routes.TERMINAL) {
                                launchSingleTop = true
                            }
                        },
                        onOpenActiveSessions = {
                            navController.navigate(Routes.TERMINAL) {
                                launchSingleTop = true
                            }
                        },
                        onSaveHost = { host ->
                            scope.launch { container.vaultStore.upsertHost(host) }
                        },
                        onDeleteHost = { host ->
                            scope.launch { container.vaultStore.deleteHost(host.id) }
                        },
                    )
                }

                composable(Routes.KEYCHAIN) {
                    KeychainScreen(
                        identities = identities,
                        onGenerateKey = { label, alg, pass ->
                            container.vaultStore.generateAndSaveSshKey(label, alg, pass)
                        },
                        onImportKey = { label, bytes, pass ->
                            container.vaultStore.importSshKey(label, bytes, pass)
                        },
                        onSavePassword = { label, pass ->
                            container.vaultStore.savePasswordIdentity(label, pass)
                        },
                        onDeleteIdentity = { identity ->
                            scope.launch { container.vaultStore.deleteIdentity(identity.id) }
                        },
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        settings = settings,
                        extraKeys = extraKeys,
                        snippets = snippets,
                        knownHosts = knownHosts,
                        onSetTmuxPrefix = { prefix ->
                            scope.launch { container.preferences.setGlobalTmuxPrefix(prefix) }
                        },
                        onSetTheme = { themeId ->
                            scope.launch {
                                container.preferences.setThemeId(themeId)
                                container.sessionManager.applyGlobalTheme(themeId)
                            }
                        },
                        onSetFontId = { fontId ->
                            scope.launch { container.preferences.setFontId(fontId) }
                        },
                        onSetFontSize = { size ->
                            scope.launch { container.preferences.setFontSizeSp(size) }
                        },
                        onSetSwipeAction = { action ->
                            scope.launch { container.preferences.setTwoFingerSwipeAction(action) }
                        },
                        onSetHardwareBarMode = { mode ->
                            scope.launch { container.preferences.setHardwareKeyboardBarMode(mode) }
                        },
                        onSetTouchCursorEnabled = { enabled ->
                            scope.launch { container.preferences.setTouchCursorEnabled(enabled) }
                        },
                        onSetBracketedPaste = { enabled ->
                            scope.launch { container.preferences.setBracketedPasteEnabled(enabled) }
                        },
                        onSetAutoReconnect = { enabled ->
                            scope.launch { container.preferences.setAutoReconnectOnNetworkChange(enabled) }
                        },
                        onSetBiometricLock = { enabled ->
                            scope.launch { container.preferences.setBiometricLockEnabled(enabled) }
                        },
                        onSetHapticFeedback = { enabled ->
                            scope.launch { container.preferences.setHapticFeedback(enabled) }
                        },
                        onReplaceExtraKeys = { updated ->
                            scope.launch { container.vaultStore.replaceExtraKeys(updated) }
                        },
                        onResetExtraKeys = {
                            scope.launch { container.vaultStore.resetExtraKeysToDefaults() }
                        },
                        onSaveSnippet = { snippet ->
                            scope.launch { container.vaultStore.upsertSnippet(snippet) }
                        },
                        onDeleteSnippet = { snippet ->
                            scope.launch { container.vaultStore.deleteSnippet(snippet.id) }
                        },
                        onDeleteKnownHost = { key ->
                            scope.launch { container.vaultStore.deleteKnownHost(key) }
                        },
                    )
                }

                composable(Routes.TERMINAL) {
                    TerminalScreen(
                        sessions = sessions,
                        activeSessionId = activeSessionId,
                        settings = settings,
                        extraKeys = extraKeys,
                        snippets = snippets,
                        onSelectSession = { container.sessionManager.selectSession(it) },
                        onCloseSession = { id ->
                            container.sessionManager.closeSession(id)
                            if (container.sessionManager.sessions.value.isEmpty()) {
                                navController.popBackStack(Routes.HOSTS, inclusive = false)
                            }
                        },
                        onCycleSession = { delta -> container.sessionManager.cycleSession(delta) },
                        onBackToHosts = {
                            navController.popBackStack(Routes.HOSTS, inclusive = false)
                        },
                        onOpenShortcutSettings = {
                            navController.navigate(Routes.SETTINGS) {
                                launchSingleTop = true
                            }
                        },
                        onSaveSnippet = { snippet ->
                            scope.launch { container.vaultStore.upsertSnippet(snippet) }
                        },
                        onDeleteSnippet = { snippet ->
                            scope.launch { container.vaultStore.deleteSnippet(snippet.id) }
                        },
                    )
                }
            }
            }
        }
    }
}
