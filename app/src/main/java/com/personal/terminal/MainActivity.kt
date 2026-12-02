package com.personal.terminal

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import androidx.core.content.ContextCompat
import com.personal.terminal.adapter.ssh.SshSessionService
import com.personal.terminal.ui.navigation.TerminalRoot
import com.personal.terminal.ui.theme.TerminalAppTheme

class MainActivity : ComponentActivity() {

    private val openTerminalTrigger = mutableIntStateOf(0)

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Android 13 이상에서 알림 권한을 거부해도 세션 서비스는 동작하므로 별도 처리하지 않는다. */ }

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
        setContent {
            TerminalAppTheme {
                TerminalRoot(
                    container = container,
                    openTerminalTrigger = openTerminalTrigger.intValue,
                )
            }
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
}
