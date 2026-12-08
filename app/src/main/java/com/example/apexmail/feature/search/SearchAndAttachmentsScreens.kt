package com.example.apexmail.feature.search

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Outbox
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.designsystem.ApexEmptyState
import com.example.apexmail.core.designsystem.ApexError
import com.example.apexmail.core.designsystem.ApexSectionLabel
import com.example.apexmail.core.designsystem.ApexStatusPill
import com.example.apexmail.core.designsystem.ApexSuccess
import com.example.apexmail.core.designsystem.ApexWarning
import com.example.apexmail.feature.ApexMailViewModel
import com.example.apexmail.feature.inbox.EmailListRow
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdvancedSearchScreen(
    viewModel: ApexMailViewModel,
    onOpenMessage: (Long) -> Unit
) {
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val savedSearches by viewModel.savedSearches.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()

    var queryInput by remember { mutableStateOf(searchState.query) }
    var includeServer by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveSearchName by remember { mutableStateOf("") }

    val accountMap = accounts.associateBy { it.id }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Advanced Search") },
            actions = {
                if (queryInput.isNotBlank()) {
                    IconButton(onClick = { showSaveDialog = true }) {
                        Icon(Icons.Default.Bookmark, contentDescription = "Save search")
                    }
                }
            }
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = queryInput,
                onValueChange = { queryInput = it },
                placeholder = { Text("Try: from:boss is:unread has:attachment") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (queryInput.isNotBlank()) {
                        IconButton(onClick = { queryInput = ""; viewModel.executeSearch("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_query_input")
            )

            // Search Operator Quick Chips
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("from:", "to:", "subject:", "has:attachment", "is:unread", "is:starred", "larger:1MB").forEach { op ->
                    AssistChip(
                        onClick = {
                            queryInput = if (queryInput.isBlank()) op else "$queryInput $op"
                        },
                        label = { Text(op, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = includeServer,
                    onClick = { includeServer = !includeServer },
                    label = { Text("Also Search Remote Server") }
                )
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { viewModel.executeSearch(queryInput, includeServer) },
                    modifier = Modifier.testTag("execute_search_button")
                ) {
                    Text("Search")
                }
            }
        }

        if (searchState.isSearchingServer) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (searchState.query.isBlank()) {
                if (savedSearches.isNotEmpty()) {
                    item { ApexSectionLabel("Saved Searches") }
                    items(savedSearches, key = { "saved_${it.id}" }) { saved ->
                        Card(
                            onClick = { queryInput = saved.query; viewModel.executeSearch(saved.query, includeServer) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(saved.name, style = MaterialTheme.typography.titleSmall)
                                    Text(saved.query, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { viewModel.deleteSavedSearch(saved.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete saved search", tint = ApexError)
                                }
                            }
                        }
                    }
                }
                if (history.isNotEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ApexSectionLabel("Recent Searches", Modifier.weight(1f))
                            TextButton(onClick = { viewModel.clearSearchHistory() }) { Text("Clear") }
                        }
                    }
                    items(history, key = { "hist_${it.id}" }) { item ->
                        Card(
                            onClick = { queryInput = item.query; viewModel.executeSearch(item.query, includeServer) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(10.dp))
                                Text(item.query, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            } else {
                item {
                    ApexSectionLabel("Local FTS4 Cached Results (${searchState.localResults.size})")
                }
                if (searchState.localResults.isEmpty()) {
                    item {
                        Text(
                            "No locally cached emails matched '${searchState.query}'.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(searchState.localResults, key = { "loc_${it.id}" }) { msg ->
                        EmailListRow(
                            message = msg,
                            account = accountMap[msg.accountId],
                            isSelected = false,
                            compact = true,
                            onClick = { onOpenMessage(msg.id) },
                            onLongClick = {},
                            onToggleStar = { viewModel.toggleStar(msg) }
                        )
                        HorizontalDivider()
                    }
                }

                if (includeServer || searchState.serverResults.isNotEmpty() || searchState.serverSearchNotice != null) {
                    item {
                        ApexSectionLabel("Remote Server Results (${searchState.serverResults.size})")
                    }
                    searchState.serverSearchNotice?.let { notice ->
                        item {
                            Text(notice, style = MaterialTheme.typography.bodySmall, color = ApexWarning)
                        }
                    }
                    items(searchState.serverResults) { remote ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(remote.senderName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    ApexStatusPill("Remote Server", MaterialTheme.colorScheme.secondary)
                                }
                                Text(remote.subject, style = MaterialTheme.typography.bodyMedium)
                                Text(remote.preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Search Filter") },
            text = {
                OutlinedTextField(
                    value = saveSearchName,
                    onValueChange = { saveSearchName = it },
                    label = { Text("Name (e.g. Unread Invoices)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (saveSearchName.isNotBlank()) {
                        viewModel.saveSearch(saveSearchName, queryInput)
                        saveSearchName = ""
                        showSaveDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachmentManagerScreen(
    viewModel: ApexMailViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val attachments by viewModel.attachments.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    var filterQuery by remember { mutableStateOf("") }

    val filtered = remember(attachments, filterQuery) {
        if (filterQuery.isBlank()) attachments
        else attachments.filter { it.fileName.contains(filterQuery, true) || it.mimeType.contains(filterQuery, true) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Attachment Manager") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    TextButton(onClick = { viewModel.clearAttachmentCache() }) { Text("Clear Cache") }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Download attachments on Wi-Fi only", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = prefs.wifiOnlyAttachments, onCheckedChange = { viewModel.setWifiOnlyAttachments(it) })
            }
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filter by filename or type (pdf, jpg, xlsx)...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (filtered.isEmpty()) {
                ApexEmptyState(
                    icon = Icons.Default.AttachFile,
                    title = "No Cached Attachments",
                    subtitle = "Attachments from synced messages will appear here with size info and safe FileProvider viewing."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filtered, key = { it.id }) { att ->
                        val dangerous = EmailValidators.isDangerousAttachment(att.fileName)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (dangerous) Icons.Default.Warning else Icons.Default.AttachFile,
                                    contentDescription = null,
                                    tint = if (dangerous) ApexError else MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(att.fileName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${EmailValidators.formatBytes(att.sizeBytes)} · ${att.mimeType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (dangerous) ApexError else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (att.isDownloaded && !att.localPath.isNullOrBlank()) {
                                    OutlinedButton(onClick = {
                                        val file = File(att.localPath)
                                        if (file.exists()) {
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(uri, att.mimeType)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                })
                                            }
                                        }
                                    }) { Text("Open") }
                                } else {
                                    ApexStatusPill("Remote", MaterialTheme.colorScheme.secondary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutboxScreen(
    viewModel: ApexMailViewModel,
    onBack: () -> Unit
) {
    val outbox by viewModel.outbox.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val accountMap = accounts.associateBy { it.id }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Outbox (${outbox.size})") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        if (outbox.isEmpty()) {
            ApexEmptyState(
                icon = Icons.Default.Outbox,
                title = "Outbox Clear",
                subtitle = "Pending, offline-queued, or failed outgoing emails appear here for retry or inspection.",
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(outbox, key = { it.id }) { item ->
                    val statusColor = when (item.status) {
                        "COMPLETED" -> ApexSuccess
                        "FAILED", "REQUIRES_AUTH" -> ApexError
                        "REQUIRES_USER_ACTION" -> ApexWarning
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(item.subject, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                ApexStatusPill(item.status, statusColor)
                            }
                            Text("To: ${item.toRecipients}", style = MaterialTheme.typography.bodySmall)
                            Text("From: ${accountMap[item.accountId]?.emailAddress ?: "Account #${item.accountId}"}", style = MaterialTheme.typography.labelSmall)
                            item.failureReason?.let { err ->
                                Text("Reason: $err", style = MaterialTheme.typography.bodySmall, color = ApexError)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.retryOutboxItem(item) }) {
                                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry Send")
                                }
                                OutlinedButton(onClick = { viewModel.deleteOutboxItem(item.id) }) {
                                    Text("Cancel / Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledEmailsScreen(
    viewModel: ApexMailViewModel,
    onBack: () -> Unit
) {
    val scheduled by viewModel.scheduledEmails.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scheduled Emails (${scheduled.size})") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = ApexWarning.copy(alpha = 0.12f)), shape = RoundedCornerShape(14.dp)) {
                Text(
                    stringResource(R.string.scheduled_send_caveat),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
            if (scheduled.isEmpty()) {
                ApexEmptyState(
                    icon = Icons.Default.ScheduleSend,
                    title = "No Scheduled Emails",
                    subtitle = "Use the Schedule Send button in the composer to queue delayed messages."
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(scheduled, key = { it.id }) { item ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.subject, style = MaterialTheme.typography.titleMedium)
                                Text("To: ${item.toRecipients}", style = MaterialTheme.typography.bodySmall)
                                Text("Scheduled: ${EmailValidators.formatTimestampFull(item.scheduledAt)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { viewModel.sendScheduledImmediately(item) }) {
                                        Icon(Icons.AutoMirrored.Filled.Send, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Send Now")
                                    }
                                    OutlinedButton(onClick = { viewModel.cancelScheduledEmail(item.id) }) { Text("Cancel") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderManagerScreen(
    viewModel: ApexMailViewModel,
    onBack: () -> Unit,
    onOpenFolder: (Long) -> Unit
) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    var showCreateDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var parentFolderPath by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Folders & Mailboxes") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = "Create folder")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.emptyTrash() }, modifier = Modifier.weight(1f)) { Text("Empty Trash") }
                OutlinedButton(onClick = { viewModel.emptySpam() }, modifier = Modifier.weight(1f)) { Text("Empty Spam") }
            }
            if (folders.isEmpty()) {
                ApexEmptyState(
                    icon = Icons.Default.Folder,
                    title = "No Folders Yet",
                    subtitle = "Add an email account to discover IMAP folders, Gmail labels, or Microsoft Graph mailboxes."
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(folders, key = { it.id }) { folder ->
                        val acc = accounts.firstOrNull { it.id == folder.accountId }
                        val caps = acc?.let { viewModel.capabilitiesFor(it) }
                        Card(
                            onClick = { onOpenFolder(folder.id) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(folder.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${acc?.emailAddress ?: ""} · ${folder.specialUse} · ${folder.unreadCount} unread",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.markFolderAsRead(folder.id) }) {
                                    Icon(Icons.Default.MarkEmailRead, contentDescription = "Mark folder read")
                                }
                                IconButton(onClick = { viewModel.toggleFolderPin(folder) }) {
                                    Icon(
                                        Icons.Default.PushPin,
                                        contentDescription = "Pin favorite",
                                        tint = if (folder.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.toggleFolderHidden(folder) }) {
                                    Icon(
                                        Icons.Default.VisibilityOff,
                                        contentDescription = "Hide folder",
                                        tint = if (folder.isHidden) ApexWarning else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (folder.specialUse == "CUSTOM" && (caps?.supportsCreateFolder != false)) {
                                    IconButton(onClick = { viewModel.deleteFolder(folder) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete folder", tint = ApexError)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        val targetAcc = accounts.firstOrNull { viewModel.capabilitiesFor(it).supportsCreateFolder }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Custom Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (targetAcc == null) {
                        Text("No IMAP/Gmail/Graph account available. POP3 accounts do not support remote folders.", color = ApexWarning)
                    } else {
                        Text("Account: ${targetAcc.emailAddress}", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it }, label = { Text("Folder Name") }, singleLine = true)
                        OutlinedTextField(value = parentFolderPath, onValueChange = { parentFolderPath = it }, label = { Text("Parent Path (optional for nested)") }, singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = targetAcc != null && newFolderName.isNotBlank(),
                    onClick = {
                        targetAcc?.let { viewModel.createFolder(it.id, newFolderName.trim(), parentFolderPath.trim().ifBlank { null }) }
                        newFolderName = ""; parentFolderPath = ""; showCreateDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }
}
