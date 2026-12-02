package com.personal.terminal.ui.hosts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.terminal.domain.model.HostProfile
import com.personal.terminal.domain.model.IdentitySummary
import com.personal.terminal.domain.model.QuickConnectTarget
import com.personal.terminal.domain.model.TmuxStartup

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostsScreen(
    hosts: List<HostProfile>,
    identities: List<IdentitySummary>,
    activeHostIds: Set<String>,
    activeSessionCount: Int,
    onConnectHost: (HostProfile) -> Unit,
    onQuickConnect: (QuickConnectTarget, Boolean) -> Unit,
    onOpenActiveSessions: () -> Unit,
    onSaveHost: (HostProfile) -> Unit,
    onDeleteHost: (HostProfile) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    var editingHost by remember { mutableStateOf<HostProfile?>(null) }
    var showQuickConnect by remember { mutableStateOf(false) }
    var deletingHost by remember { mutableStateOf<HostProfile?>(null) }

    val filtered = remember(hosts, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) hosts else hosts.filter {
            it.label.lowercase().contains(q) ||
                it.address.value.lowercase().contains(q) ||
                it.username.value.lowercase().contains(q) ||
                (it.groupName?.lowercase()?.contains(q) == true)
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { it.groupName?.takeIf { g -> g.isNotBlank() } ?: "Hosts" }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Terminal", fontWeight = FontWeight.SemiBold) },
                actions = {
                    if (activeSessionCount > 0) {
                        Surface(
                            onClick = onOpenActiveSessions,
                            color = Color(0xFF213626),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.padding(end = 4.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFA6E3A1)),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "$activeSessionCount Active",
                                    color = Color(0xFFA6E3A1),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showQuickConnect = true }) {
                        Icon(Icons.Default.Bolt, contentDescription = "Quick Connect")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingHost = null
                    showEditor = true
                },
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Host")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search hosts, IP, or group...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            )

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Default.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                            modifier = Modifier.size(56.dp),
                        )
                        Text(
                            text = if (hosts.isEmpty()) "No hosts saved yet" else "No matching hosts",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Tap + to add your Mac/Linux server or ⚡ for Quick Connect.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    grouped.forEach { (group, groupHosts) ->
                        item(key = "header_$group") {
                            Text(
                                text = group.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
                            )
                        }
                        items(groupHosts, key = { it.id }) { host ->
                            HostCard(
                                host = host,
                                isActive = host.id in activeHostIds,
                                onConnect = { onConnectHost(host) },
                                onEdit = {
                                    editingHost = host
                                    showEditor = true
                                },
                                onDelete = { deletingHost = host },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        HostEditorSheet(
            initial = editingHost,
            identities = identities,
            onDismiss = { showEditor = false },
            onSave = {
                onSaveHost(it)
                showEditor = false
            },
        )
    }

    if (showQuickConnect) {
        QuickConnectDialog(
            onDismiss = { showQuickConnect = false },
            onConnect = { target, tmux ->
                showQuickConnect = false
                onQuickConnect(target, tmux)
            },
        )
    }

    deletingHost?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingHost = null },
            title = { Text("Delete Host?") },
            text = { Text("Remove \"${target.label}\" (${target.username.value}@${target.address.value})?") },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteHost(target)
                    deletingHost = null
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingHost = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun HostCard(
    host: HostProfile,
    isActive: Boolean,
    onConnect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onConnect),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isActive) Color(0xFF213626) else Color(0xFF24273A)),
            ) {
                Icon(
                    Icons.Default.Terminal,
                    contentDescription = null,
                    tint = if (isActive) Color(0xFFA6E3A1) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = host.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFA6E3A1)),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${host.username.value}@${host.hostPortKey}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val autoAttach = host.tmuxStartup as? TmuxStartup.AutoAttach
                    if (autoAttach != null) {
                        Surface(
                            color = Color(0xFF2A3656),
                            shape = RoundedCornerShape(5.dp),
                        ) {
                            Text(
                                text = "tmux:${autoAttach.sessionName.value}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = Color(0xFF89B4FA),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Host Options")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickConnectDialog(
    onDismiss: () -> Unit,
    onConnect: (QuickConnectTarget, Boolean) -> Unit,
) {
    var target by remember { mutableStateOf("") }
    var tmuxAttach by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Connect") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = target,
                    onValueChange = {
                        target = it
                        error = null
                    },
                    label = { Text("user@host[:port]") },
                    placeholder = { Text("ubuntu@192.168.1.10:22") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = tmuxAttach,
                        onCheckedChange = { tmuxAttach = it },
                    )
                    Text("Auto-attach tmux (main)", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                QuickConnectTarget.parse(target)
                    .onSuccess { parsed -> onConnect(parsed, tmuxAttach) }
                    .onFailure { error = "Format: user@hostname or user@hostname:2222" }
            }) {
                Text("Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
