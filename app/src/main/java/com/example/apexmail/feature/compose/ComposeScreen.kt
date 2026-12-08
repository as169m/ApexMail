package com.example.apexmail.feature.compose

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatClear
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.apexmail.core.common.AccountClassification
import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.common.TemplateEngine
import com.example.apexmail.core.database.EmailDraftEntity
import com.example.apexmail.core.database.EmailTemplateEntity
import com.example.apexmail.core.designsystem.ApexWarning
import com.example.apexmail.feature.ApexMailViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComposeEmailScreen(
    viewModel: ApexMailViewModel,
    replyMessageId: Long? = null,
    replyMode: String? = null,
    draftId: Long? = null,
    initialTo: String = "",
    initialSubject: String = "",
    initialBody: String = "",
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    val signatures by viewModel.signatures.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val frequentContacts by viewModel.frequentContacts.collectAsStateWithLifecycle()

    var selectedAccountId by remember(accounts) { mutableStateOf(accounts.firstOrNull { it.isDefaultSending }?.id ?: accounts.firstOrNull()?.id ?: 0L) }
    var toText by remember { mutableStateOf(initialTo) }
    var ccText by remember { mutableStateOf("") }
    var bccText by remember { mutableStateOf("") }
    var showCcBcc by remember { mutableStateOf(false) }
    var subject by remember { mutableStateOf(initialSubject) }
    var body by remember { mutableStateOf(initialBody) }
    var isHtmlMode by remember { mutableStateOf(true) }
    var isHighPriority by remember { mutableStateOf(false) }
    var requestReadReceipt by remember { mutableStateOf(false) }
    var activeDraftId by remember { mutableStateOf(draftId ?: 0L) }

    val undoStack = remember { mutableStateListOf<String>() }
    val redoStack = remember { mutableStateListOf<String>() }
    val attachedFiles = remember { mutableStateListOf<File>() }

    var showAccountMenu by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var selectedTemplateForVars by remember { mutableStateOf<EmailTemplateEntity?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var preSendWarning by remember { mutableStateOf<String?>(null) }
    var inReplyToId by remember { mutableStateOf<String?>(null) }

    // Pre-fill when replying/forwarding or editing a draft
    val replyMessage by (replyMessageId?.let { viewModel.observeMessage(it) }
        ?: kotlinx.coroutines.flow.flowOf(null)).collectAsStateWithLifecycle(null)

    LaunchedEffect(replyMessage, replyMode) {
        val m = replyMessage ?: return@LaunchedEffect
        selectedAccountId = m.accountId
        inReplyToId = m.remoteMessageId
        when (replyMode) {
            "REPLY" -> {
                toText = m.replyTo?.ifBlank { m.senderEmail } ?: m.senderEmail
                subject = if (m.subject.startsWith("Re:", true)) m.subject else "Re: ${m.subject}"
                body = "\n\n--- On ${EmailValidators.formatTimestampFull(m.receivedAt)}, ${m.senderName} wrote: ---\n> ${m.bodyPlain.replace("\n", "\n> ")}"
            }
            "REPLY_ALL" -> {
                toText = m.senderEmail
                ccText = m.ccSummary
                showCcBcc = ccText.isNotBlank()
                subject = if (m.subject.startsWith("Re:", true)) m.subject else "Re: ${m.subject}"
                body = "\n\n--- On ${EmailValidators.formatTimestampFull(m.receivedAt)}, ${m.senderName} wrote: ---\n> ${m.bodyPlain.replace("\n", "\n> ")}"
            }
            "FORWARD" -> {
                subject = if (m.subject.startsWith("Fwd:", true)) m.subject else "Fwd: ${m.subject}"
                body = "\n\n--- Forwarded Message ---\nFrom: ${m.senderName} <${m.senderEmail}>\nSubject: ${m.subject}\n\n${m.bodyPlain}"
            }
            "EDIT_NEW" -> {
                toText = m.recipientSummary
                subject = m.subject
                body = m.bodyPlain
            }
        }
    }

    // Apply default signature for new compose
    LaunchedEffect(signatures) {
        if (replyMessageId == null && draftId == null && body.isBlank()) {
            val defaultSig = signatures.firstOrNull { it.defaultForNew }
            if (defaultSig != null) {
                body = "\n\n--\n${defaultSig.contentText}"
            }
        }
    }

    // SAF zero-permission attachment picker
    val attachPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val name = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                } ?: "attachment_${System.currentTimeMillis()}"
                val dir = File(context.cacheDir, "compose_attachments").apply { mkdirs() }
                val dest = File(dir, name.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { out -> input.copyTo(out) }
                }
                attachedFiles += dest
                if (EmailValidators.isDangerousAttachment(dest.name)) {
                    viewModel.showMessage("Warning: '${dest.name}' is a potentially restricted file type.")
                }
                if (dest.length() > 15 * 1024 * 1024L) {
                    viewModel.showMessage("Large attachment warning: ${EmailValidators.formatBytes(dest.length())} may exceed provider limits.")
                }
            }
        }
    }

    val activeAccount = accounts.firstOrNull { it.id == selectedAccountId }

    fun updateBodyWithUndo(newBody: String) {
        undoStack += body
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
        body = newBody
    }

    fun executeSend(bypassWarnings: Boolean = false) {
        val toList = EmailValidators.parseAddressList(toText)
        if (activeAccount == null) {
            viewModel.showMessage("Add and select an email account first.")
            return
        }
        if (toList.isEmpty() || toList.any { !EmailValidators.isValidEmail(it) }) {
            viewModel.showMessage("Enter at least one valid recipient email address.")
            return
        }

        if (!bypassWarnings) {
            val warnings = mutableListOf<String>()
            if (subject.isBlank()) warnings += "• Subject line is empty."
            if ((body.contains("attach", ignoreCase = true) || body.contains("enclosed", ignoreCase = true)) && attachedFiles.isEmpty()) {
                warnings += "• Your message mentions an attachment, but no file is attached."
            }
            if (activeAccount.classification == AccountClassification.BUSINESS.name) {
                val myDomain = EmailValidators.extractDomain(activeAccount.emailAddress)
                val external = toList.filter { EmailValidators.extractDomain(it) != myDomain }
                if (external.isNotEmpty()) {
                    warnings += "• External recipient warning (Business account): ${external.joinToString(", ")}"
                }
            }
            val totalAttachBytes = attachedFiles.sumOf { it.length() }
            if (totalAttachBytes > 20 * 1024 * 1024L) {
                warnings += "• Large attachments (${EmailValidators.formatBytes(totalAttachBytes)}) may be rejected by SMTP servers."
            }
            if (warnings.isNotEmpty()) {
                preSendWarning = warnings.joinToString("\n")
                return
            }
        }

        val htmlOut = if (isHtmlMode) body.replace("\n", "<br/>") else null
        viewModel.sendEmailNow(
            accountId = activeAccount.id,
            fromIdentity = activeAccount.emailAddress,
            to = toText,
            cc = ccText,
            bcc = bccText,
            subject = subject.ifBlank { "(No Subject)" },
            bodyPlain = body,
            bodyHtml = htmlOut,
            attachmentPaths = attachedFiles.map { it.absolutePath },
            inReplyTo = inReplyToId,
            isHighPriority = isHighPriority,
            requestReadReceipt = requestReadReceipt,
            draftIdToDelete = activeDraftId.takeIf { it > 0 }
        )
        onClose()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Compose") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (activeAccount != null && (toText.isNotBlank() || subject.isNotBlank() || body.isNotBlank())) {
                            viewModel.saveDraft(
                                EmailDraftEntity(
                                    id = activeDraftId,
                                    accountId = activeAccount.id,
                                    toRecipients = toText,
                                    ccRecipients = ccText,
                                    bccRecipients = bccText,
                                    subject = subject,
                                    bodyPlain = body,
                                    bodyHtml = body.replace("\n", "<br/>"),
                                    isHtml = isHtmlMode,
                                    attachmentPaths = attachedFiles.joinToString("|") { it.absolutePath },
                                    inReplyTo = inReplyToId,
                                    isHighPriority = isHighPriority,
                                    requestReadReceipt = requestReadReceipt
                                )
                            )
                        }
                        onClose()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back and save draft")
                    }
                },
                actions = {
                    IconButton(onClick = { attachPicker.launch(arrayOf("*/*")) }, modifier = Modifier.testTag("compose_attach_button")) {
                        Icon(Icons.Default.AttachFile, contentDescription = "Attach file")
                    }
                    IconButton(onClick = { showTemplatesDialog = true }, modifier = Modifier.testTag("compose_templates_button")) {
                        Icon(Icons.Default.Description, contentDescription = "Insert template")
                    }
                    IconButton(onClick = { showScheduleDialog = true }, modifier = Modifier.testTag("compose_schedule_button")) {
                        Icon(Icons.Default.ScheduleSend, contentDescription = "Schedule send")
                    }
                    IconButton(
                        onClick = { executeSend(false) },
                        modifier = Modifier.testTag("compose_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send email", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // From Account Selector
            Card(
                onClick = { showAccountMenu = true },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("From: ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        activeAccount?.let { "${it.displayName} <${it.emailAddress}>" } ?: "No account configured",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }
                DropdownMenu(expanded = showAccountMenu, onDismissRequest = { showAccountMenu = false }) {
                    accounts.forEach { acc ->
                        DropdownMenuItem(
                            text = { Text("${acc.nickname.ifBlank { acc.displayName }} (${acc.emailAddress})") },
                            onClick = { selectedAccountId = acc.id; showAccountMenu = false }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = toText,
                onValueChange = { toText = it },
                label = { Text("To") },
                trailingIcon = {
                    TextButton(onClick = { showCcBcc = !showCcBcc }) { Text(if (showCcBcc) "Hide" else "CC/BCC") }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("compose_to_input")
            )

            // Contact autocomplete suggestions
            val lastToken = toText.substringAfterLast(',').trim()
            val suggestions = remember(lastToken, contacts, frequentContacts) {
                if (lastToken.length >= 2) {
                    contacts.filter {
                        it.fullName.contains(lastToken, true) || it.primaryEmail.contains(lastToken, true)
                    }.take(4)
                } else if (toText.isBlank()) {
                    frequentContacts.take(3)
                } else emptyList()
            }
            if (suggestions.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEach { c ->
                        AssistChip(
                            onClick = {
                                val prefix = if (toText.contains(',')) toText.substringBeforeLast(',') + ", " else ""
                                toText = "$prefix${c.primaryEmail}, "
                            },
                            label = { Text("${c.fullName} (${c.primaryEmail})", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            if (showCcBcc) {
                OutlinedTextField(value = ccText, onValueChange = { ccText = it }, label = { Text("CC") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bccText, onValueChange = { bccText = it }, label = { Text("BCC") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }

            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text("Subject") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("compose_subject_input")
            )

            // Rich-Text Formatting & Undo/Redo Toolbar
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = {
                    if (undoStack.isNotEmpty()) {
                        redoStack += body
                        body = undoStack.removeAt(undoStack.lastIndex)
                    }
                }) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
                IconButton(onClick = {
                    if (redoStack.isNotEmpty()) {
                        undoStack += body
                        body = redoStack.removeAt(redoStack.lastIndex)
                    }
                }) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo") }
                if (isHtmlMode) {
                    IconButton(onClick = { updateBodyWithUndo("$body<b>bold</b> ") }) { Icon(Icons.Default.FormatBold, contentDescription = "Bold") }
                    IconButton(onClick = { updateBodyWithUndo("$body<i>italic</i> ") }) { Icon(Icons.Default.FormatItalic, contentDescription = "Italic") }
                    IconButton(onClick = { updateBodyWithUndo("$body<u>underline</u> ") }) { Icon(Icons.Default.FormatUnderlined, contentDescription = "Underline") }
                    IconButton(onClick = { updateBodyWithUndo("$body<s>strike</s> ") }) { Icon(Icons.Default.FormatStrikethrough, contentDescription = "Strikethrough") }
                    IconButton(onClick = { updateBodyWithUndo("$body\n<ul><li>Item</li></ul>") }) { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "List") }
                    IconButton(onClick = { updateBodyWithUndo("$body\n<blockquote>Quote</blockquote>") }) { Icon(Icons.Default.FormatQuote, contentDescription = "Quote") }
                    IconButton(onClick = { updateBodyWithUndo("$body<a href=\"https://\">link</a> ") }) { Icon(Icons.Default.Link, contentDescription = "Hyperlink") }
                    IconButton(onClick = { updateBodyWithUndo(body.replace(Regex("<[^>]+>"), "")) }) { Icon(Icons.Default.FormatClear, contentDescription = "Clear formatting") }
                }
            }

            OutlinedTextField(
                value = body,
                onValueChange = { updateBodyWithUndo(it) },
                label = { Text(if (isHtmlMode) "Message Body (HTML / Rich Text)" else "Message Body (Plain Text)") },
                minLines = 8,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("compose_body_input")
            )

            // Attached files list
            if (attachedFiles.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    attachedFiles.forEach { file ->
                        InputChip(
                            selected = true,
                            onClick = { attachedFiles.remove(file) },
                            label = { Text("${file.name} (${EmailValidators.formatBytes(file.length())})") },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "Remove attachment", modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }

            // Options row
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = isHtmlMode,
                    onClick = { isHtmlMode = !isHtmlMode },
                    label = { Text(if (isHtmlMode) "HTML Mode" else "Plain Text") }
                )
                FilterChip(
                    selected = isHighPriority,
                    onClick = { isHighPriority = !isHighPriority },
                    leadingIcon = { Icon(Icons.Default.PriorityHigh, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("High Priority") }
                )
                FilterChip(
                    selected = requestReadReceipt,
                    onClick = { requestReadReceipt = !requestReadReceipt },
                    label = { Text("Read Receipt (Optional)") }
                )
                AssistChip(
                    onClick = {
                        activeAccount?.let { acc ->
                            viewModel.saveDraft(
                                EmailDraftEntity(
                                    id = activeDraftId,
                                    accountId = acc.id,
                                    toRecipients = toText,
                                    ccRecipients = ccText,
                                    bccRecipients = bccText,
                                    subject = subject,
                                    bodyPlain = body,
                                    bodyHtml = body.replace("\n", "<br/>"),
                                    isHtml = isHtmlMode
                                )
                            ) { savedId ->
                                activeDraftId = savedId
                                viewModel.showMessage("Draft saved.")
                            }
                        }
                    },
                    leadingIcon = { Icon(Icons.Default.Save, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Save Draft") }
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // Pre-send warnings dialog
    preSendWarning?.let { warning ->
        AlertDialog(
            onDismissRequest = { preSendWarning = null },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = ApexWarning) },
            title = { Text("Check Before Sending") },
            text = { Text(warning) },
            confirmButton = {
                Button(onClick = { preSendWarning = null; executeSend(bypassWarnings = true) }) {
                    Text("Send Anyway")
                }
            },
            dismissButton = {
                TextButton(onClick = { preSendWarning = null }) { Text("Edit Message") }
            }
        )
    }

    // Template Picker Dialog
    if (showTemplatesDialog) {
        AlertDialog(
            onDismissRequest = { showTemplatesDialog = false },
            title = { Text("Insert Email Template") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    templates.forEach { tpl ->
                        Card(
                            onClick = {
                                showTemplatesDialog = false
                                selectedTemplateForVars = tpl
                            },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(tpl.name, style = MaterialTheme.typography.titleSmall)
                                Text(tpl.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTemplatesDialog = false }) { Text("Close") } }
        )
    }

    // Template Variable Fill Dialog
    selectedTemplateForVars?.let { tpl ->
        var customerName by remember { mutableStateOf("") }
        var companyName by remember { mutableStateOf("") }
        var projectName by remember { mutableStateOf("") }
        var invoiceNumber by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { selectedTemplateForVars = null },
            title = { Text("Fill Template: ${tpl.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = customerName, onValueChange = { customerName = it }, label = { Text("Customer Name") }, singleLine = true)
                    OutlinedTextField(value = companyName, onValueChange = { companyName = it }, label = { Text("Company Name") }, singleLine = true)
                    OutlinedTextField(value = projectName, onValueChange = { projectName = it }, label = { Text("Project Name") }, singleLine = true)
                    OutlinedTextField(value = invoiceNumber, onValueChange = { invoiceNumber = it }, label = { Text("Invoice Number") }, singleLine = true)
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val values = mapOf(
                        "customer_name" to customerName,
                        "company_name" to companyName,
                        "sender_name" to (activeAccount?.displayName ?: ""),
                        "date" to EmailValidators.formatTimestampShort(System.currentTimeMillis()),
                        "project_name" to projectName,
                        "invoice_number" to invoiceNumber,
                        "amount" to amount
                    )
                    subject = TemplateEngine.render(tpl.subject, values)
                    updateBodyWithUndo(TemplateEngine.render(tpl.body, values))
                    selectedTemplateForVars = null
                }) { Text("Insert") }
            },
            dismissButton = { TextButton(onClick = { selectedTemplateForVars = null }) { Text("Cancel") } }
        )
    }

    // Schedule Send Dialog
    if (showScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text("Schedule Email Delivery") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.scheduled_send_caveat), style = MaterialTheme.typography.bodySmall, color = ApexWarning)
                    listOf(1 to "In 1 hour", 4 to "In 4 hours", 18 to "Tomorrow morning (18h)", 48 to "In 2 days").forEach { (hrs, label) ->
                        Button(
                            onClick = {
                                activeAccount?.let { acc ->
                                    viewModel.scheduleEmail(
                                        accountId = acc.id,
                                        to = toText,
                                        cc = ccText,
                                        bcc = bccText,
                                        subject = subject.ifBlank { "(No Subject)" },
                                        bodyPlain = body,
                                        bodyHtml = if (isHtmlMode) body.replace("\n", "<br/>") else null,
                                        attachmentPaths = attachedFiles.map { it.absolutePath },
                                        isHighPriority = isHighPriority,
                                        requestReadReceipt = requestReadReceipt,
                                        scheduledAtMillis = System.currentTimeMillis() + hrs * 3_600_000L
                                    )
                                    showScheduleDialog = false
                                    onClose()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(label) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showScheduleDialog = false }) { Text("Cancel") } }
        )
    }
}
