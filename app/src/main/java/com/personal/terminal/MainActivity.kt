package com.personal.terminal

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.personal.terminal.adapter.crypto.BiometricAuthHelper
import com.personal.terminal.adapter.ssh.SshSessionService
import com.personal.terminal.domain.input.AppLockPolicy
import com.personal.terminal.ui.navigation.TerminalRoot
import com.personal.terminal.ui.theme.TerminalAppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private val openTerminalTrigger = mutableIntStateOf(0)
    private val settingsReady = mutableStateOf(false)
    private val biometricLockEnabled = mutableStateOf(false)
    private val isAppLocked = mutableStateOf(false)
    private val lockErrorMessage = mutableStateOf<String?>(null)

    private var backgroundedAtMs: Long? = null
    private var promptInFlight = false

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Android 13 이상에서 알림 권한을 거부해도 Foreground Service는 동작하므로 결과를 따로 쓰지 않는다. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        handleIntent(intent)

        val container = (application as TerminalApp).container
        lifecycleScope.launch {
            val initial = container.preferences.settingsFlow.first()
            biometricLockEnabled.value = initial.biometricLockEnabled
            isAppLocked.value = AppLockPolicy.initialLocked(initial.biometricLockEnabled)
            updateWindowSecureFlag(initial.biometricLockEnabled)
            settingsReady.value = true
            if (isAppLocked.value) {
                triggerBiometricUnlock()
            }
        }

        setContent {
            val settings by container.preferences.settingsFlow.collectAsState(initial = null)
            LaunchedEffect(settings?.biometricLockEnabled) {
                val enabled = settings?.biometricLockEnabled ?: return@LaunchedEffect
                biometricLockEnabled.value = enabled
                updateWindowSecureFlag(enabled)
                if (!enabled) {
                    isAppLocked.value = false
                    lockErrorMessage.value = null
                }
            }

            TerminalAppTheme {
                when {
                    !settingsReady.value -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ComposeColor(0xFF11111B)),
                        )
                    }
                    isAppLocked.value -> {
                        BiometricLockOverlay(
                            errorMessage = lockErrorMessage.value,
                            onUnlockClick = { triggerBiometricUnlock() },
                        )
                    }
                    else -> {
                        TerminalRoot(
                            container = container,
                            openTerminalTrigger = openTerminalTrigger.intValue,
                        )
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            backgroundedAtMs = SystemClock.elapsedRealtime()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!settingsReady.value) return
        val shouldLock = AppLockPolicy.shouldLockOnResume(
            biometricEnabled = biometricLockEnabled.value,
            currentlyLocked = isAppLocked.value,
            backgroundedAtMs = backgroundedAtMs,
            nowMs = SystemClock.elapsedRealtime(),
        )
        backgroundedAtMs = null
        if (shouldLock) {
            isAppLocked.value = true
            triggerBiometricUnlock()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(SshSessionService.EXTRA_OPEN_TERMINAL, false) == true) {
            openTerminalTrigger.intValue++
        }
    }

    private fun updateWindowSecureFlag(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun triggerBiometricUnlock() {
        if (promptInFlight || !isAppLocked.value) return
        if (!BiometricAuthHelper.canAuthenticate(this)) {
            // 기기에서 생체 인증과 화면 잠금이 모두 꺼져 있으면 사용자가 잠금 화면에 갇히지 않도록 앱 잠금을 푼다.
            isAppLocked.value = false
            return
        }
        promptInFlight = true
        lockErrorMessage.value = null
        BiometricAuthHelper.authenticate(
            activity = this,
            title = "Unlock Terminal",
            subtitle = "Authenticate to access SSH hosts and keys",
            onSuccess = {
                promptInFlight = false
                isAppLocked.value = false
                lockErrorMessage.value = null
            },
            onFailure = { msg ->
                promptInFlight = false
                lockErrorMessage.value = msg
            },
        )
    }
}

@Composable
private fun BiometricLockOverlay(
    errorMessage: String?,
    onUnlockClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ComposeColor(0xFF11111B))
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Terminal Locked",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = ComposeColor(0xFFCDD6F4),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Authenticate to access your SSH keys and active sessions.",
            style = MaterialTheme.typography.bodySmall,
            color = ComposeColor(0xFFA6ADC8),
        )
        errorMessage?.let { msg ->
            Spacer(Modifier.height(12.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlockClick) {
            Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text("Unlock")
        }
    }
}
