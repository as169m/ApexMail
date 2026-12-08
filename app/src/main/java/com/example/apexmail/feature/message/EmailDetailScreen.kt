package com.example.apexmail.feature.message

import android.content.Intent
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.ReplyAll
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.common.HtmlSanitizer
import com.example.apexmail.core.common.IcsParser
import com.example.apexmail.core.common.SecurityRiskLevel
import com.example.apexmail.core.database.ContactEntity
import com.example.apexmail.core.database.EmailReminderEntity
import com.example.apexmail.core.database.EmailTaskEntity
import com.example.apexmail.core.database.FollowUpRecordEntity
import com.example.apexmail.core.designsystem.AccountAvatar
import com.example.apexmail.core.designsystem.ApexError
import com.example.apexmail.core.designsystem.ApexStatusPill
import com.example.apexmail.core.designsystem.ApexSuccess
import com.example.apexmail.core.designsystem.ApexWarning
import com.example.apexmail.core.designsystem.JetBrainsMonoFont
import com.example.apexmail.feature.ApexMailViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmailDetailScreen(
    messageId: Long,
    viewModel: ApexMailViewModel,
    onBack: () -> Unit,
    onReply: (Long, String) -> Unit // (messageId, mode: REPLY | REPLY_ALL | FORWARD | EDIT_NEW)
) {
    val context = LocalContext.current
    val message by viewModel.observeMessage(messageId).collectAsStateWithLifecycle(null)
    val attachments by viewModel.observeAttachmentsForMessage(messageId).collectAsStateWithLifecycle(emptyList())
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()

    var blockRemoteImages by remember(prefs.blockRemoteImages) { mutableStateOf(prefs.blockRemoteImages) }
    var showHeadersDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showSnoozeDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val msg = message
    val threadMessages by (msg?.threadId?.let { viewModel.observeThread(it) }
        ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsStateWithLifecycle(emptyList())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Message", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (msg != null) {
                        IconButton(onClick = { viewModel.archiveMessages(listOf(msg.id)); onBack() }) {
                            Icon(Icons.Default.Archive, contentDescription = "Archive")
                        }
                        IconButton(onClick = { viewModel.moveToTrash(listOf(msg.id)); onBack() }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More actions")
                        }
                        DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Mark as unread") },
                                onClick = { viewModel.markRead(listOf(msg.id), false); showMoreMenu = false; onBack() }
                            )
                            DropdownMenuItem(
                                text = { Text("Snooze") },
                                leadingIcon = { Icon(Icons.Default.Snooze, null) },
                                onClick = { showMoreMenu = false; showSnoozeDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Move to folder") },
                                leadingIcon = { Icon(Icons.Default.FolderOpen, null) },
                                onClick = { showMoreMenu = false; showMoveDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Create Task from Email") },
                                leadingIcon = { Icon(Icons.Default.AddTask, null) },
                                onClick = {
                                    viewModel.saveTask(
                                        EmailTaskEntity(
                                            messageId = msg.id,
                                            title = msg.subject,
                                            description = "From: ${msg.senderEmail}\n${msg.preview}",
                                            dueAt = System.currentTimeMillis() + 48 * 3_600_000L
                                        )
                                    )
                                    showMoreMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Track Follow-Up") },
                                leadingIcon = { Icon(Icons.Default.Schedule, null) },
                                onClick = {
                                    viewModel.saveFollowUp(
                                        FollowUpRecordEntity(
                                            messageId = msg.id,
                                            accountId = msg.accountId,
                                            recipientEmail = msg.senderEmail,
                                            subject = msg.subject,
                                            followUpAt = System.currentTimeMillis() + 72 * 3_600_000L
                                        )
                                    )
                                    showMoreMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Create Reminder") },
                                leadingIcon = { Icon(Icons.Default.CalendarMonth, null) },
                                onClick = {
                                    viewModel.saveReminder(
                                        EmailReminderEntity(
                                            messageId = msg.id,
                                            title = "Reminder: ${msg.subject}",
                                            remindAt = System.currentTimeMillis() + 24 * 3_600_000L
                                        )
                                    )
                                    showMoreMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Add Sender to Contacts") },
                                leadingIcon = { Icon(Icons.Default.PersonAdd, null) },
                                onClick = {
                                    viewModel.saveContact(ContactEntity(fullName = msg.senderName, primaryEmail = msg.senderEmail))
                                    showMoreMenu = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Edit as New Message") },
                                onClick = { showMoreMenu = false; onReply(msg.id, "EDIT_NEW") }
                            )
                            DropdownMenuItem(
                                text = { Text("Print / Export PDF") },
                                leadingIcon = { Icon(Icons.Default.Print, null) },
                                onClick = {
                                    showMoreMenu = false
                                    webViewRef?.let { wv ->
                                        val pm = context.getSystemService(PrintManager::class.java)
                                        pm?.print("ApexMail_${msg.id}", wv.createPrintDocumentAdapter(msg.subject), PrintAttributes.Builder().build())
                                    } ?: viewModel.showMessage("Open HTML view to print/export PDF.")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Export as EML") },
                                leadingIcon = { Icon(Icons.Default.Share, null) },
                                onClick = {
                                    showMoreMenu = false
                                    val dir = File(context.filesDir, "exports").apply { mkdirs() }
                                    val eml = File(dir, "email_${msg.id}.eml")
                                    eml.writeText("${msg.rawHeaders}\nSubject: ${msg.subject}\nFrom: ${msg.senderEmail}\n\n${msg.bodyPlain}")
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", eml)
                                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                        type = "message/rfc822"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }, "Export EML"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("View Full Headers & Source") },
                                leadingIcon = { Icon(Icons.Default.Code, null) },
                                onClick = { showMoreMenu = false; showHeadersDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Report Spam") },
                                leadingIcon = { Icon(Icons.Default.Report, null) },
                                onClick = { viewModel.reportSpam(listOf(msg.id)); showMoreMenu = false; onBack() }
                            )
                            DropdownMenuItem(
                                text = { Text("Block Sender Locally") },
                                leadingIcon = { Icon(Icons.Default.Block, null) },
                                onClick = { viewModel.blockSender(msg.senderEmail); showMoreMenu = false }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (msg == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Message not found.")
            }
            return@Scaffold
        }

        val accountColor = accounts.firstOrNull { it.id == msg.accountId }?.colorHex ?: 0xFF2563EB
        val sanitized = remember(msg.bodyHtml, msg.bodyPlain, blockRemoteImages) {
            val raw = msg.bodyHtml ?: "<pre>${msg.bodyPlain.replace("<", "&lt;").replace(">", "&gt;")}</pre>"
            HtmlSanitizer.sanitize(raw, blockRemoteImages)
        }
        val parsedIcs = remember(msg.icsPayload) { msg.icsPayload?.let { IcsParser.parse(it) } }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Subject + Star
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = msg.subject,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { viewModel.toggleStar(msg) }) {
                    Icon(
                        if (msg.isStarred) Icons.Default.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Star",
                        tint = if (msg.isStarred) ApexWarning else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Advisory Security Banner (SPF/DKIM/DMARC/Phishing)
            val risk = runCatching { SecurityRiskLevel.valueOf(msg.securityRisk) }.getOrDefault(SecurityRiskLevel.SAFE)
            if (msg.securitySummary.isNotBlank() || risk != SecurityRiskLevel.SAFE) {
                val bannerColor = when (risk) {
                    SecurityRiskLevel.HIGH_CAUTION -> ApexError
                    SecurityRiskLevel.ADVISORY -> ApexWarning
                    SecurityRiskLevel.SAFE -> ApexSuccess
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = bannerColor.copy(alpha = 0.12f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(
                            if (risk == SecurityRiskLevel.SAFE) Icons.Default.Shield else Icons.Default.Warning,
                            contentDescription = null,
                            tint = bannerColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = when (risk) {
                                    SecurityRiskLevel.HIGH_CAUTION -> "Advisory Security Warning"
                                    SecurityRiskLevel.ADVISORY -> "Security Notice"
                                    SecurityRiskLevel.SAFE -> "Message Security Info"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = bannerColor
                            )
                            Text(
                                text = msg.securitySummary.ifBlank { "SPF/DKIM/DMARC not reported by server." },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // Remote tracking image privacy bar
            if (sanitized.blockedRemoteImages > 0 && blockRemoteImages) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${sanitized.blockedRemoteImages} remote image(s) blocked for tracking protection.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { blockRemoteImages = false }) { Text("Load") }
                    }
                }
            }

            // Sender & Recipients Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AccountAvatar(msg.senderName, accountColor, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(msg.senderName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(msg.senderEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        ApexStatusPill(msg.smartCategory, MaterialTheme.colorScheme.primary)
                    }
                    Text("To: ${msg.recipientSummary.ifBlank { "(Undisclosed)" }}", style = MaterialTheme.typography.bodySmall)
                    if (msg.ccSummary.isNotBlank()) {
                        Text("CC: ${msg.ccSummary}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        EmailValidators.formatTimestampFull(msg.receivedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ICS Meeting Invitation Card
            parsedIcs?.let { ics ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Text("Meeting Invitation: ${ics.summary}", style = MaterialTheme.typography.titleMedium)
                        }
                        if (ics.location.isNotBlank()) Text("Location: ${ics.location}", style = MaterialTheme.typography.bodySmall)
                        Text("Starts: ${EmailValidators.formatTimestampFull(ics.startMillis)}", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                viewModel.saveReminder(
                                    EmailReminderEntity(
                                        messageId = msg.id,
                                        title = ics.summary,
                                        notes = ics.location,
                                        remindAt = ics.startMillis
                                    )
                                )
                                viewModel.showMessage("Invitation accepted & added to Calendar agenda.")
                            }) { Text("Accept") }
                            OutlinedButton(onClick = { viewModel.showMessage("Marked tentative.") }) { Text("Tentative") }
                            TextButton(onClick = { viewModel.showMessage("Declined invitation.") }) { Text("Decline") }
                        }
                    }
                }
            }

            // Sandboxed Hardened WebView (JS disabled, File/Content access disabled)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.loadsImagesAutomatically = !blockRemoteImages
                            settings.builtInZoomControls = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val url = request?.url?.toString().orEmpty()
                                    if (url.startsWith("https://") || url.startsWith("http://")) {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, request?.url)) }
                                    }
                                    return true
                                }
                            }
                            webViewRef = this
                        }
                    },
                    update = { wv ->
                        wv.settings.loadsImagesAutomatically = !blockRemoteImages
                        wv.loadDataWithBaseURL(null, sanitized.sanitizedHtml, "text/html", "UTF-8", null)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                )
            }

            // Attachments section
            if (attachments.isNotEmpty()) {
                Text("Attachments (${attachments.size})", style = MaterialTheme.typography.titleMedium)
                attachments.forEach { att ->
                    val dangerous = EmailValidators.isDangerousAttachment(att.fileName)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (dangerous) Icons.Default.Warning else Icons.Default.AttachFile,
                                contentDescription = null,
                                tint = if (dangerous) ApexError else MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(att.fileName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${EmailValidators.formatBytes(att.sizeBytes)} · ${if (dangerous) "Potentially dangerous file type" else att.mimeType}",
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
                                        }.onFailure { viewModel.showMessage("No viewer app installed for ${att.mimeType}") }
                                    }
                                }) { Text("Open") }
                            }
                        }
                    }
                }
            }

            // Conversation Thread History
            if (threadMessages.size > 1) {
                HorizontalDivider()
                Text("Conversation Thread (${threadMessages.size})", style = MaterialTheme.typography.titleMedium)
                threadMessages.filter { it.id != msg.id }.forEach { sibling ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${sibling.senderName} · ${EmailValidators.formatTimestampShort(sibling.receivedAt)}", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(4.dp))
                            Text(sibling.bodyPlain.take(260), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // Quick Reply Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onReply(msg.id, "REPLY") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reply_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reply")
                }
                OutlinedButton(
                    onClick = { onReply(msg.id, "REPLY_ALL") },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ReplyAll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("All")
                }
                OutlinedButton(
                    onClick = { onReply(msg.id, "FORWARD") },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fwd")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showHeadersDialog && msg != null) {
        AlertDialog(
            onDismissRequest = { showHeadersDialog = false },
            title = { Text("Original Headers & Source") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = msg.rawHeaders.ifBlank { "Message-ID: ${msg.remoteMessageId}\nFrom: ${msg.senderEmail}\nTo: ${msg.recipientSummary}" },
                        fontFamily = JetBrainsMonoFont,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showHeadersDialog = false }) { Text("Close") } }
        )
    }

    if (showMoveDialog && msg != null) {
        val accountFolders = folders.filter { it.accountId == msg.accountId }
        AlertDialog(
            onDismissRequest = { showMoveDialog = false },
            title = { Text("Move to Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    accountFolders.forEach { folder ->
                        TextButton(
                            onClick = {
                                viewModel.moveMessageToFolder(msg.id, folder.id)
                                showMoveDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(folder.displayName)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMoveDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSnoozeDialog && msg != null) {
        AlertDialog(
            onDismissRequest = { showSnoozeDialog = false },
            title = { Text("Snooze Email") },
            text = {
                Column {
                    listOf(2 to "In 2 hours", 6 to "Later today (6h)", 24 to "Tomorrow (24h)", 72 to "In 3 days").forEach { (hrs, label) ->
                        TextButton(
                            onClick = {
                                viewModel.snoozeMessage(msg.id, hrs)
                                showSnoozeDialog = false
                                onBack()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSnoozeDialog = false }) { Text("Cancel") } }
        )
    }
}
