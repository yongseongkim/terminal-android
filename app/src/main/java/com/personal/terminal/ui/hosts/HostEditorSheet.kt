package com.personal.terminal.ui.hosts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.personal.terminal.domain.model.AuthKind
import com.personal.terminal.domain.model.HostAddress
import com.personal.terminal.domain.model.HostAuth
import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.IdentitySummary
import com.personal.terminal.domain.model.KeyChord
import com.personal.terminal.domain.model.Port
import com.personal.terminal.domain.model.TmuxSessionName
import com.personal.terminal.domain.model.TmuxStartup
import com.personal.terminal.domain.model.Username
import com.personal.terminal.ui.theme.TerminalThemes

private enum class StartupSelection {
    AUTO_ATTACH,
    NONE,
    CUSTOM,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HostEditorSheet(
    initial: HostProfile?,
    identities: List<IdentitySummary>,
    onDismiss: () -> Unit,
    onSave: (HostProfile) -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )

    var label by remember(initial) { mutableStateOf(initial?.label ?: "") }
    var hostname by remember(initial) { mutableStateOf(initial?.address?.value ?: "") }
    var portText by remember(initial) { mutableStateOf((initial?.port ?: Port.DEFAULT).value.toString()) }
    var username by remember(initial) { mutableStateOf(initial?.username?.value ?: "") }
    var groupName by remember(initial) { mutableStateOf(initial?.groupName ?: "") }
    var selectedIdentityId by remember(initial) {
        mutableStateOf((initial?.auth as? HostAuth.SavedIdentity)?.identityId)
    }
    var startupSelection by remember(initial) {
        mutableStateOf(
            when (initial?.tmuxStartup) {
                is TmuxStartup.None -> StartupSelection.NONE
                is TmuxStartup.CustomCommand -> StartupSelection.CUSTOM
                else -> StartupSelection.AUTO_ATTACH
            },
        )
    }
    var tmuxSessionName by remember(initial) {
        mutableStateOf(
            (initial?.tmuxStartup as? TmuxStartup.AutoAttach)?.sessionName?.value ?: "main",
        )
    }
    var startupCommand by remember(initial) {
        mutableStateOf((initial?.tmuxStartup as? TmuxStartup.CustomCommand)?.command ?: "")
    }
    var tmuxPrefixOverride by remember(initial) {
        mutableStateOf(initial?.tmuxPrefixOverride?.toSpec() ?: "")
    }
    var selectedThemeId by remember(initial) { mutableStateOf(initial?.themeId) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var identityDropdownOpen by remember { mutableStateOf(false) }
    var themeDropdownOpen by remember { mutableStateOf(false) }

    val selectedIdentityLabel = identities.firstOrNull { it.id == selectedIdentityId }?.let {
        "${it.label} (${if (it.kind == AuthKind.SSH_KEY) it.keyAlgorithm ?: "Key" else "Password"})"
    } ?: "Ask Password on Connect"

    val selectedThemeLabel = selectedThemeId?.let { TerminalThemes.byId(it).name } ?: "Use Global Theme"

    val canSave = hostname.isNotBlank() && username.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (initial == null) "Add Host" else "Edit Host",
                style = MaterialTheme.typography.titleLarge,
            )

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Label (e.g., Dev Mac, Prod API)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = hostname,
                    onValueChange = { hostname = it; errorMessage = null },
                    label = { Text("Host / IP") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5); errorMessage = null },
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.38f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; errorMessage = null },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("Group (optional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            ExposedDropdownMenuBox(
                expanded = identityDropdownOpen,
                onExpandedChange = { identityDropdownOpen = it },
            ) {
                OutlinedTextField(
                    value = selectedIdentityLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Authentication (Keychain)") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = identityDropdownOpen) },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                )
                DropdownMenu(
                    expanded = identityDropdownOpen,
                    onDismissRequest = { identityDropdownOpen = false },
                    modifier = Modifier.exposedDropdownSize(),
                ) {
                    DropdownMenuItem(
                        text = { Text("Ask Password on Connect") },
                        onClick = {
                            selectedIdentityId = null
                            identityDropdownOpen = false
                        },
                    )
                    identities.forEach { identity ->
                        val suffix = if (identity.kind == AuthKind.SSH_KEY) {
                            identity.keyAlgorithm ?: "SSH Key"
                        } else {
                            "Password"
                        }
                        DropdownMenuItem(
                            text = { Text("${identity.label} ($suffix)") },
                            onClick = {
                                selectedIdentityId = identity.id
                                identityDropdownOpen = false
                            },
                        )
                    }
                }
            }

            Text(
                text = "tmux Startup Mode",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp),
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = startupSelection == StartupSelection.AUTO_ATTACH,
                    onClick = { startupSelection = StartupSelection.AUTO_ATTACH },
                    label = { Text("Auto-Attach tmux") },
                )
                FilterChip(
                    selected = startupSelection == StartupSelection.NONE,
                    onClick = { startupSelection = StartupSelection.NONE },
                    label = { Text("Plain Shell") },
                )
                FilterChip(
                    selected = startupSelection == StartupSelection.CUSTOM,
                    onClick = { startupSelection = StartupSelection.CUSTOM },
                    label = { Text("Custom Command") },
                )
            }

            when (startupSelection) {
                StartupSelection.AUTO_ATTACH -> {
                    val preview = TmuxStartup.AutoAttach(TmuxSessionName.fromRaw(tmuxSessionName)).toShellCommand()
                    OutlinedTextField(
                        value = tmuxSessionName,
                        onValueChange = { tmuxSessionName = it },
                        label = { Text("tmux Session Name") },
                        supportingText = { Text("Runs: $preview") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                StartupSelection.CUSTOM -> {
                    OutlinedTextField(
                        value = startupCommand,
                        onValueChange = { startupCommand = it; errorMessage = null },
                        label = { Text("Startup Command") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                StartupSelection.NONE -> Unit
            }

            OutlinedTextField(
                value = tmuxPrefixOverride,
                onValueChange = { tmuxPrefixOverride = it.uppercase(); errorMessage = null },
                label = { Text("Per-Host tmux Prefix Override (optional)") },
                placeholder = { Text("Leave empty for global (e.g., CTRL+X)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            ExposedDropdownMenuBox(
                expanded = themeDropdownOpen,
                onExpandedChange = { themeDropdownOpen = it },
            ) {
                OutlinedTextField(
                    value = selectedThemeLabel,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Terminal Theme") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = themeDropdownOpen) },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                )
                DropdownMenu(
                    expanded = themeDropdownOpen,
                    onDismissRequest = { themeDropdownOpen = false },
                    modifier = Modifier.exposedDropdownSize(),
                ) {
                    DropdownMenuItem(
                        text = { Text("Use Global Theme") },
                        onClick = {
                            selectedThemeId = null
                            themeDropdownOpen = false
                        },
                    )
                    TerminalThemes.all.forEach { theme ->
                        DropdownMenuItem(
                            text = { Text(theme.name) },
                            onClick = {
                                selectedThemeId = theme.id
                                themeDropdownOpen = false
                            },
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = canSave,
                    onClick = {
                        val address = HostAddress.parse(hostname).getOrElse {
                            errorMessage = "Enter a valid hostname or IP."
                            return@Button
                        }
                        val user = Username.parse(username).getOrElse {
                            errorMessage = "Enter a username."
                            return@Button
                        }
                        val port = Port.parse(portText).getOrElse {
                            errorMessage = "Port must be between 1 and 65535."
                            return@Button
                        }
                        val startup = when (startupSelection) {
                            StartupSelection.NONE -> TmuxStartup.None
                            StartupSelection.AUTO_ATTACH -> TmuxStartup.AutoAttach(
                                TmuxSessionName.fromRaw(tmuxSessionName),
                            )
                            StartupSelection.CUSTOM -> TmuxStartup.custom(startupCommand).getOrElse {
                                errorMessage = "Enter a startup command."
                                return@Button
                            }
                        }
                        val prefixOverride = tmuxPrefixOverride.trim().takeIf { it.isNotEmpty() }?.let { raw ->
                            KeyChord.parse(raw).getOrElse {
                                errorMessage = "Invalid prefix chord (e.g., CTRL+X)."
                                return@Button
                            }
                        }

                        val finalLabel = label.trim().ifEmpty { "${user.value}@${address.value}" }
                        val profile = (initial ?: HostProfile(
                            label = finalLabel,
                            address = address,
                            username = user,
                        )).copy(
                            label = finalLabel,
                            address = address,
                            port = port,
                            username = user,
                            groupName = groupName.trim().takeIf { it.isNotEmpty() },
                            auth = selectedIdentityId?.let { HostAuth.SavedIdentity(it) }
                                ?: HostAuth.AskOnConnect,
                            tmuxStartup = startup,
                            tmuxPrefixOverride = prefixOverride,
                            themeId = selectedThemeId,
                        )
                        onSave(profile)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save Host")
                }
            }
        }
    }
}
