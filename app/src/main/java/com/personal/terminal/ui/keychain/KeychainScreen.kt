package com.personal.terminal.ui.keychain

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Password
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.terminal.domain.model.AuthKind
import com.personal.terminal.domain.model.IdentitySummary
import com.personal.terminal.domain.model.KeyAlgorithm
import kotlinx.coroutines.launch

private enum class AddIdentityMode {
    GENERATE_KEY,
    IMPORT_KEY,
    PASSWORD,
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KeychainScreen(
    identities: List<IdentitySummary>,
    onGenerateKey: suspend (label: String, algorithm: KeyAlgorithm, passphrase: String?) -> Result<IdentitySummary>,
    onImportKey: suspend (label: String, privateKeyBytes: ByteArray, passphrase: String?) -> Result<IdentitySummary>,
    onSavePassword: suspend (label: String, password: String) -> Unit,
    onDeleteIdentity: (IdentitySummary) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddDialog by remember { mutableStateOf(false) }
    var deletingIdentity by remember { mutableStateOf<IdentitySummary?>(null) }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        scope.launch { snackbarHostState.showSnackbar("Copied public key to clipboard") }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Keychain", fontWeight = FontWeight.SemiBold) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add Key or Password")
            }
        },
    ) { innerPadding ->
        if (identities.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Default.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                        modifier = Modifier.size(56.dp),
                    )
                    Text("No saved keys or passwords", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Generate an Ed25519 key (recommended) or import your existing key. Secrets are encrypted with Android Keystore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(identities, key = { it.id }) { item ->
                    IdentityCard(
                        identity = item,
                        onCopyPublicKey = item.publicKey?.let { pk ->
                            { copyToClipboard(item.label, pk) }
                        },
                        onDelete = { deletingIdentity = item },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddIdentityDialog(
            onDismiss = { showAddDialog = false },
            onGenerate = { label, alg, pass, onError ->
                scope.launch {
                    onGenerateKey(label, alg, pass)
                        .onSuccess {
                            showAddDialog = false
                            snackbarHostState.showSnackbar("Generated ${alg.displayName} key \"$label\"")
                        }
                        .onFailure { onError(it.message ?: "Key generation failed") }
                }
            },
            onImport = { label, bytes, pass, onError ->
                scope.launch {
                    onImportKey(label, bytes, pass)
                        .onSuccess {
                            showAddDialog = false
                            snackbarHostState.showSnackbar("Imported SSH key \"$label\"")
                        }
                        .onFailure { onError(it.message ?: "Failed to import key") }
                }
            },
            onSavePassword = { label, password ->
                scope.launch {
                    onSavePassword(label, password)
                    showAddDialog = false
                    snackbarHostState.showSnackbar("Saved password \"$label\"")
                }
            },
        )
    }

    deletingIdentity?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingIdentity = null },
            title = { Text("Delete Credential?") },
            text = { Text("Permanently remove \"${target.label}\" from Keychain?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteIdentity(target)
                    deletingIdentity = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingIdentity = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun IdentityCard(
    identity: IdentitySummary,
    onCopyPublicKey: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val isKey = identity.kind == AuthKind.SSH_KEY
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isKey) Color(0xFF2A3656) else Color(0xFF332D22)),
                ) {
                    Icon(
                        imageVector = if (isKey) Icons.Default.Key else Icons.Default.Password,
                        contentDescription = null,
                        tint = if (isKey) Color(0xFF89B4FA) else Color(0xFFF9E2AF),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = identity.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (isKey) {
                            "${identity.keyAlgorithm ?: "SSH Key"} • Encrypted in Android Keystore"
                        } else {
                            "Password • Encrypted in Android Keystore"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (onCopyPublicKey != null) {
                    IconButton(onClick = onCopyPublicKey) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Copy Public Key",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                    )
                }
            }

            if (!identity.fingerprint.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = Color(0xFF11111B),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = identity.fingerprint,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = Color(0xFFA6ADC8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddIdentityDialog(
    onDismiss: () -> Unit,
    onGenerate: (label: String, algorithm: KeyAlgorithm, passphrase: String?, onError: (String) -> Unit) -> Unit,
    onImport: (label: String, bytes: ByteArray, passphrase: String?, onError: (String) -> Unit) -> Unit,
    onSavePassword: (label: String, password: String) -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(AddIdentityMode.GENERATE_KEY) }
    var label by remember { mutableStateOf("") }
    var algorithm by remember { mutableStateOf(KeyAlgorithm.ED25519) }
    var passphrase by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var importedKeyText by remember { mutableStateOf("") }
    var importedKeyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.onSuccess { bytes ->
                if (bytes != null) {
                    importedKeyBytes = bytes
                    importedKeyText = bytes.toString(Charsets.UTF_8)
                    error = null
                }
            }.onFailure {
                error = "Failed to read key file: ${it.message}"
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Add to Keychain") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = mode == AddIdentityMode.GENERATE_KEY,
                        onClick = { mode = AddIdentityMode.GENERATE_KEY; error = null },
                        label = { Text("Generate Key") },
                    )
                    FilterChip(
                        selected = mode == AddIdentityMode.IMPORT_KEY,
                        onClick = { mode = AddIdentityMode.IMPORT_KEY; error = null },
                        label = { Text("Import Key") },
                    )
                    FilterChip(
                        selected = mode == AddIdentityMode.PASSWORD,
                        onClick = { mode = AddIdentityMode.PASSWORD; error = null },
                        label = { Text("Password") },
                    )
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it; error = null },
                    label = { Text("Label (e.g., Personal Ed25519)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                when (mode) {
                    AddIdentityMode.GENERATE_KEY -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KeyAlgorithm.entries.forEach { alg ->
                                FilterChip(
                                    selected = algorithm == alg,
                                    onClick = { algorithm = alg },
                                    label = { Text(alg.displayName) },
                                )
                            }
                        }
                        if (algorithm == KeyAlgorithm.ED25519) {
                            Text(
                                text = "Generated in OpenSSH format and encrypted at rest via Android Keystore (AES-256-GCM).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            OutlinedTextField(
                                value = passphrase,
                                onValueChange = { passphrase = it },
                                label = { Text("Passphrase (optional)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    AddIdentityMode.IMPORT_KEY -> {
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (importedKeyBytes != null) "Key File Loaded" else "Pick Private Key File")
                        }
                        OutlinedTextField(
                            value = importedKeyText,
                            onValueChange = {
                                importedKeyText = it
                                importedKeyBytes = it.toByteArray(Charsets.UTF_8)
                                error = null
                            },
                            label = { Text("Or paste OpenSSH / PEM Private Key") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("Key Passphrase (if encrypted)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    AddIdentityMode.PASSWORD -> {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it; error = null },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (error != null) {
                    Text(
                        text = error!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && label.isNotBlank(),
                onClick = {
                    when (mode) {
                        AddIdentityMode.GENERATE_KEY -> {
                            busy = true
                            onGenerate(label, algorithm, passphrase.takeIf { it.isNotEmpty() }) { msg ->
                                busy = false
                                error = msg
                            }
                        }
                        AddIdentityMode.IMPORT_KEY -> {
                            val bytes = importedKeyBytes?.takeIf { it.isNotEmpty() }
                            if (bytes == null) {
                                error = "Select or paste a private key first."
                            } else {
                                busy = true
                                onImport(label, bytes, passphrase.takeIf { it.isNotEmpty() }) { msg ->
                                    busy = false
                                    error = msg
                                }
                            }
                        }
                        AddIdentityMode.PASSWORD -> {
                            if (password.isEmpty()) {
                                error = "Enter a password."
                            } else {
                                onSavePassword(label, password)
                            }
                        }
                    }
                },
            ) {
                Text(if (busy) "Working..." else "Save")
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        },
    )
}
