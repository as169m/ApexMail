package com.example.apexmail.feature.productivity

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.common.TaskPriority
import com.example.apexmail.core.database.ContactEntity
import com.example.apexmail.core.database.ContactGroupEntity
import com.example.apexmail.core.database.EmailReminderEntity
import com.example.apexmail.core.database.EmailRuleEntity
import com.example.apexmail.core.database.EmailSignatureEntity
import com.example.apexmail.core.database.EmailTaskEntity
import com.example.apexmail.core.database.EmailTemplateEntity
import com.example.apexmail.core.database.FollowUpRecordEntity
import com.example.apexmail.core.designsystem.AccountAvatar
import com.example.apexmail.core.designsystem.ApexEmptyState
import com.example.apexmail.core.designsystem.ApexError
import com.example.apexmail.core.designsystem.ApexMetricTile
import com.example.apexmail.core.designsystem.ApexSectionLabel
import com.example.apexmail.core.designsystem.ApexStatusPill
import com.example.apexmail.core.designsystem.ApexSuccess
import com.example.apexmail.core.designsystem.ApexWarning
import com.example.apexmail.feature.ApexMailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(viewModel: ApexMailViewModel) {
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    var showAddDialog by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.MEDIUM) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(title = { Text("Email Tasks (${tasks.count { !it.isCompleted }})") })
            if (tasks.isEmpty()) {
                ApexEmptyState(
                    icon = Icons.Default.CheckBox,
                    title = "No Action Tasks Yet",
                    subtitle = "Convert any email into an actionable task or add one directly here.",
                    actionLabel = "New Task",
                    onAction = { showAddDialog = true }
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tasks, key = { it.id }) { task ->
                        val pColor = when (task.priority) {
                            "URGENT" -> ApexError
                            "HIGH" -> ApexWarning
                            "LOW" -> ApexSuccess
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = task.isCompleted, onCheckedChange = { viewModel.toggleTaskCompleted(task) })
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        task.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                                    )
                                    if (task.description.isNotBlank()) {
                                        Text(task.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        ApexStatusPill(task.priority, pColor)
                                        task.dueAt?.let {
                                            ApexStatusPill("Due ${EmailValidators.formatTimestampShort(it)}", MaterialTheme.colorScheme.secondary)
                                        }
                                    }
                                }
                                IconButton(onClick = { viewModel.deleteTask(task.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete task", tint = ApexError)
                                }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { showAddDialog = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).testTag("add_task_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add task")
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Task") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task Title") }, singleLine = true)
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Notes / Description") })
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TaskPriority.entries.forEach { p ->
                            FilterChip(selected = priority == p, onClick = { priority = p }, label = { Text(p.label, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank()) {
                        viewModel.saveTask(
                            EmailTaskEntity(
                                title = title.trim(),
                                description = description.trim(),
                                priority = priority.name,
                                dueAt = System.currentTimeMillis() + 48 * 3_600_000L
                            )
                        )
                        title = ""; description = ""; showAddDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarRemindersScreen(viewModel: ApexMailViewModel) {
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val followUps by viewModel.followUps.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val scheduled by viewModel.scheduledEmails.collectAsStateWithLifecycle()
    var agendaRange by remember { mutableIntStateOf(0) } // 0=Daily, 1=Weekly, 2=Monthly
    var showAddReminder by remember { mutableStateOf(false) }
    var reminderTitle by remember { mutableStateOf("") }

    val horizonMillis = when (agendaRange) {
        0 -> System.currentTimeMillis() + 86_400_000L
        1 -> System.currentTimeMillis() + 7 * 86_400_000L
        else -> System.currentTimeMillis() + 30 * 86_400_000L
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(title = { Text("Calendar & Agenda") })
            TabRow(selectedTabIndex = agendaRange) {
                listOf("Daily", "Weekly", "Monthly").forEachIndexed { idx, label ->
                    Tab(selected = agendaRange == idx, onClick = { agendaRange = idx }, text = { Text(label) })
                }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val activeReminders = reminders.filter { !it.isCompleted && it.remindAt <= horizonMillis }
                val activeFollowUps = followUps.filter { !it.isCompleted && it.followUpAt <= horizonMillis }
                val activeTasks = tasks.filter { !it.isCompleted && (it.dueAt ?: Long.MAX_VALUE) <= horizonMillis }

                if (activeReminders.isEmpty() && activeFollowUps.isEmpty() && activeTasks.isEmpty() && scheduled.isEmpty()) {
                    item {
                        ApexEmptyState(
                            icon = Icons.Default.CalendarMonth,
                            title = "Clear Agenda",
                            subtitle = "Email reminders, follow-up due dates, ICS invitations, scheduled sends, and task deadlines appear here.",
                            actionLabel = "Add Reminder",
                            onAction = { showAddReminder = true }
                        )
                    }
                } else {
                    if (activeReminders.isNotEmpty()) {
                        item { ApexSectionLabel("Email & Meeting Reminders") }
                        items(activeReminders, key = { "rem_${it.id}" }) { r ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = r.isCompleted, onCheckedChange = { viewModel.toggleReminderCompleted(r) })
                                    Column(Modifier.weight(1f)) {
                                        Text(r.title, style = MaterialTheme.typography.titleSmall)
                                        Text(EmailValidators.formatTimestampFull(r.remindAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    IconButton(onClick = { viewModel.deleteReminder(r.id) }) { Icon(Icons.Default.Delete, "Delete", tint = ApexError) }
                                }
                            }
                        }
                    }
                    if (activeFollowUps.isNotEmpty()) {
                        item { ApexSectionLabel("Follow-Up Deadlines") }
                        items(activeFollowUps, key = { "fu_${it.id}" }) { f ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Schedule, null, tint = ApexWarning)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(f.subject, style = MaterialTheme.typography.titleSmall)
                                        Text("Awaiting ${f.recipientEmail} · ${EmailValidators.formatTimestampShort(f.followUpAt)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    if (activeTasks.isNotEmpty()) {
                        item { ApexSectionLabel("Task Deadlines") }
                        items(activeTasks, key = { "td_${it.id}" }) { t ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckBox, null, tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(t.title, style = MaterialTheme.typography.titleSmall)
                                        t.dueAt?.let { Text("Due ${EmailValidators.formatTimestampFull(it)}", style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { showAddReminder = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add reminder")
        }
    }

    if (showAddReminder) {
        AlertDialog(
            onDismissRequest = { showAddReminder = false },
            title = { Text("New Reminder") },
            text = { OutlinedTextField(value = reminderTitle, onValueChange = { reminderTitle = it }, label = { Text("Reminder Title") }) },
            confirmButton = {
                Button(onClick = {
                    if (reminderTitle.isNotBlank()) {
                        viewModel.saveReminder(EmailReminderEntity(title = reminderTitle.trim(), remindAt = System.currentTimeMillis() + 3_600_000L))
                        reminderTitle = ""; showAddReminder = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddReminder = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowUpTrackerScreen(
    viewModel: ApexMailViewModel,
    onBack: () -> Unit,
    onComposeFollowUp: (String, String) -> Unit
) {
    val followUps by viewModel.followUps.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }
    var recipient by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Follow-Up Tracker") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showDialog = true }) { Icon(Icons.Default.Add, "Add follow-up") }
        }
    ) { padding ->
        if (followUps.isEmpty()) {
            ApexEmptyState(
                icon = Icons.Default.Schedule,
                title = "No Pending Follow-Ups",
                subtitle = "Track unanswered client proposals, quotations, and awaited replies.",
                actionLabel = "Add Follow-Up",
                onAction = { showDialog = true },
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(modifier = Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(followUps, key = { it.id }) { fu ->
                    val overdue = !fu.isCompleted && fu.followUpAt < System.currentTimeMillis()
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = fu.isCompleted, onCheckedChange = { viewModel.toggleFollowUpCompleted(fu) })
                                Column(Modifier.weight(1f)) {
                                    Text(fu.subject, style = MaterialTheme.typography.titleMedium)
                                    Text("Awaiting: ${fu.recipientEmail}", style = MaterialTheme.typography.bodySmall)
                                }
                                ApexStatusPill(if (fu.isCompleted) "Done" else if (overdue) "Overdue" else "Pending", if (fu.isCompleted) ApexSuccess else if (overdue) ApexError else ApexWarning)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onComposeFollowUp(fu.recipientEmail, "Follow-up: ${fu.subject}") }) {
                                    Text("Send Follow-Up")
                                }
                                TextButton(onClick = { viewModel.deleteFollowUp(fu.id) }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Track Awaiting Response") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = recipient, onValueChange = { recipient = it }, label = { Text("Client / Recipient Email") }, singleLine = true)
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject / Topic") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (recipient.isNotBlank() && subject.isNotBlank()) {
                        viewModel.saveFollowUp(FollowUpRecordEntity(recipientEmail = recipient.trim(), subject = subject.trim(), followUpAt = System.currentTimeMillis() + 72 * 3_600_000L))
                        recipient = ""; subject = ""; showDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val templates by viewModel.templates.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Business") }
    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Email Templates (${templates.size})") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, "New template") }
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(
                    "Supports variables: {{customer_name}}, {{company_name}}, {{sender_name}}, {{date}}, {{invoice_number}}, {{project_name}}, {{amount}}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            items(templates, key = { it.id }) { tpl ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Description, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(tpl.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            ApexStatusPill(tpl.category, MaterialTheme.colorScheme.secondary)
                            IconButton(onClick = { viewModel.deleteTemplate(tpl.id) }) { Icon(Icons.Default.Delete, "Delete", tint = ApexError) }
                        }
                        Text("Subject: ${tpl.subject}", style = MaterialTheme.typography.labelLarge)
                        Text(tpl.body.take(150), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Create Template") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Template Name") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Body (use {{variables}})") }, minLines = 4)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && body.isNotBlank()) {
                        viewModel.saveTemplate(EmailTemplateEntity(name = name, category = category, subject = subject, body = body))
                        name = ""; subject = ""; body = ""; showAdd = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignaturesScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val signatures by viewModel.signatures.collectAsStateWithLifecycle()
    var showAdd by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("OFFICIAL") }
    var content by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var forNew by remember { mutableStateOf(true) }
    var forReply by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Signature Manager") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, "New signature") }
        }
    ) { padding ->
        if (signatures.isEmpty()) {
            ApexEmptyState(
                icon = Icons.Default.Draw,
                title = "No Signatures Configured",
                subtitle = "Create personal, official, or HTML company signatures with separate defaults for new mail, replies, and forwards.",
                actionLabel = "Create Signature",
                onAction = { showAdd = true },
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(modifier = Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(signatures, key = { it.id }) { sig ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(sig.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                ApexStatusPill(sig.signatureType, MaterialTheme.colorScheme.primary)
                                IconButton(onClick = { viewModel.deleteSignature(sig.id) }) { Icon(Icons.Default.Delete, "Delete", tint = ApexError) }
                            }
                            Text(sig.contentText, style = MaterialTheme.typography.bodySmall)
                            if (sig.websiteUrl.isNotBlank()) Text(sig.websiteUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (sig.defaultForNew) ApexStatusPill("Default New", ApexSuccess)
                                if (sig.defaultForReply) ApexStatusPill("Default Reply", MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Signature") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Signature Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("PERSONAL", "OFFICIAL", "COMPANY").forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Signature Text / HTML") }, minLines = 3)
                    OutlinedTextField(value = website, onValueChange = { website = it }, label = { Text("Website URL (optional)") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Default for new emails", modifier = Modifier.weight(1f))
                        Switch(checked = forNew, onCheckedChange = { forNew = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Default for replies", modifier = Modifier.weight(1f))
                        Switch(checked = forReply, onCheckedChange = { forReply = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && content.isNotBlank()) {
                        viewModel.saveSignature(
                            EmailSignatureEntity(
                                name = name,
                                signatureType = type,
                                contentText = content,
                                websiteUrl = website,
                                defaultForNew = forNew,
                                defaultForReply = forReply
                            )
                        )
                        name = ""; content = ""; website = ""; showAdd = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val allConditions by viewModel.ruleConditions.collectAsStateWithLifecycle()
    val allActions by viewModel.ruleActions.collectAsStateWithLifecycle()

    var showCreate by remember { mutableStateOf(false) }
    var ruleName by remember { mutableStateOf("") }
    var condField by remember { mutableStateOf("SENDER_CONTAINS") }
    var condValue by remember { mutableStateOf("") }
    var actionType by remember { mutableStateOf("MARK_IMPORTANT") }
    var matchAll by remember { mutableStateOf(true) }
    var stopProcessing by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Email Rules & Filters") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { viewModel.applyRulesToExistingMessages() }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Apply rules to existing emails")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreate = true }) { Icon(Icons.Default.Add, "Create rule") }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Local automation rules run during sync and on-demand across cached emails.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (rules.isEmpty()) {
                ApexEmptyState(
                    icon = Icons.Default.AutoFixHigh,
                    title = "No Automation Rules Yet",
                    subtitle = "Automatically star invoices, silence newsletters, categorize business clients, or create reminders.",
                    actionLabel = "Create Rule",
                    onAction = { showCreate = true }
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(rules, key = { it.id }) { rule ->
                        val conds = allConditions.filter { it.ruleId == rule.id }
                        val acts = allActions.filter { it.ruleId == rule.id }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(rule.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Switch(checked = rule.isEnabled, onCheckedChange = { viewModel.toggleRuleEnabled(rule) })
                                    IconButton(onClick = { viewModel.deleteRule(rule.id) }) { Icon(Icons.Default.Delete, "Delete", tint = ApexError) }
                                }
                                Text(
                                    "IF (${if (rule.matchAll) "ALL" else "ANY"}): ${conds.joinToString { "${it.field}='${it.value}'" }}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    "THEN: ${acts.joinToString { it.actionType }} · Executed ${rule.executionCount}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("Create Email Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ruleName, onValueChange = { ruleName = it }, label = { Text("Rule Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("SENDER_CONTAINS" to "Sender", "SUBJECT_CONTAINS" to "Subject", "SENDER_DOMAIN" to "Domain").forEach { (k, l) ->
                            FilterChip(selected = condField == k, onClick = { condField = k }, label = { Text(l) })
                        }
                    }
                    OutlinedTextField(value = condValue, onValueChange = { condValue = it }, label = { Text("Match Value") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("MARK_IMPORTANT" to "Important", "STAR" to "Star", "ARCHIVE" to "Archive", "MARK_READ" to "Read").forEach { (k, l) ->
                            FilterChip(selected = actionType == k, onClick = { actionType = k }, label = { Text(l, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Stop subsequent rules on match", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Switch(checked = stopProcessing, onCheckedChange = { stopProcessing = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (ruleName.isNotBlank() && condValue.isNotBlank()) {
                        viewModel.saveRule(
                            EmailRuleEntity(name = ruleName, matchAll = matchAll, stopProcessing = stopProcessing),
                            conditions = listOf(condField to condValue),
                            actions = listOf(actionType to "")
                        )
                        ruleName = ""; condValue = ""; showCreate = false
                    }
                }) { Text("Save Rule") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    viewModel: ApexMailViewModel,
    onBack: () -> Unit,
    onComposeTo: (String) -> Unit
) {
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    val groups by viewModel.contactGroups.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var showAddContact by remember { mutableStateOf(false) }
    var showAddGroup by remember { mutableStateOf(false) }

    val contactsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.setAndroidContactsSync(granted)
        viewModel.showMessage(if (granted) "Android Contacts integration enabled." else "Contacts permission denied.")
    }

    var cName by remember { mutableStateOf("") }
    var cEmail by remember { mutableStateOf("") }
    var cCompany by remember { mutableStateOf("") }
    var cPhone by remember { mutableStateOf("") }
    var gName by remember { mutableStateOf("") }

    val duplicatesCount = remember(contacts) {
        contacts.groupBy { it.primaryEmail.lowercase() }.count { it.value.size > 1 }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Contacts & Groups") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    TextButton(onClick = {
                        val vcf = viewModel.exportContactsVcf()
                        viewModel.showMessage("VCF ready (${vcf.length} bytes, ${contacts.size} contacts).")
                    }) { Text("Export VCF") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { if (tab == 0) showAddContact = true else showAddGroup = true }) {
                Icon(Icons.Default.Add, "Add")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Contacts (${contacts.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Groups (${groups.size})") })
            }
            if (tab == 0) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Optional Android Contacts Integration", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = prefs.androidContactsSyncEnabled,
                            onCheckedChange = { want ->
                                if (want) contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                                else viewModel.setAndroidContactsSync(false)
                            }
                        )
                    }
                    if (duplicatesCount > 0) {
                        ApexStatusPill("$duplicatesCount duplicate email address(es) detected", ApexWarning)
                    }
                    OutlinedTextField(value = search, onValueChange = { search = it }, placeholder = { Text("Search contacts...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                val visible = contacts.filter {
                    search.isBlank() || it.fullName.contains(search, true) || it.primaryEmail.contains(search, true) || it.company.contains(search, true)
                }
                if (visible.isEmpty()) {
                    ApexEmptyState(Icons.Default.Contacts, "No Contacts Yet", "Add frequently contacted colleagues and clients for fast compose autocomplete.")
                } else {
                    LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visible, key = { it.id }) { c ->
                            Card(onClick = { onComposeTo(c.primaryEmail) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AccountAvatar(c.fullName, 0xFF2563EB, 40.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(c.fullName, style = MaterialTheme.typography.titleSmall)
                                        Text(c.primaryEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (c.company.isNotBlank()) Text(c.company, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (c.isFavorite) Icon(Icons.Default.Star, null, tint = ApexWarning)
                                    IconButton(onClick = { viewModel.deleteContact(c.id) }) { Icon(Icons.Default.Delete, "Delete", tint = ApexError) }
                                }
                            }
                        }
                    }
                }
            } else {
                if (groups.isEmpty()) {
                    ApexEmptyState(Icons.Default.Group, "No Distribution Groups", "Group frequent recipients (e.g. Executive Team, Clients) for one-tap emailing.")
                } else {
                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(groups, key = { it.id }) { g ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Group, null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(g.name, style = MaterialTheme.typography.titleMedium)
                                        if (g.description.isNotBlank()) Text(g.description, style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = { viewModel.deleteContactGroup(g.id) }) { Icon(Icons.Default.Delete, "Delete", tint = ApexError) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddContact) {
        AlertDialog(
            onDismissRequest = { showAddContact = false },
            title = { Text("Add Contact") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cName, onValueChange = { cName = it }, label = { Text("Full Name") }, singleLine = true)
                    OutlinedTextField(value = cEmail, onValueChange = { cEmail = it }, label = { Text("Email Address") }, singleLine = true)
                    OutlinedTextField(value = cCompany, onValueChange = { cCompany = it }, label = { Text("Company") }, singleLine = true)
                    OutlinedTextField(value = cPhone, onValueChange = { cPhone = it }, label = { Text("Phone") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (cName.isNotBlank() && EmailValidators.isValidEmail(cEmail)) {
                        viewModel.saveContact(ContactEntity(fullName = cName.trim(), primaryEmail = cEmail.trim(), company = cCompany.trim(), phone = cPhone.trim()))
                        cName = ""; cEmail = ""; cCompany = ""; cPhone = ""; showAddContact = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddContact = false }) { Text("Cancel") } }
        )
    }

    if (showAddGroup) {
        AlertDialog(
            onDismissRequest = { showAddGroup = false },
            title = { Text("Create Distribution Group") },
            text = { OutlinedTextField(value = gName, onValueChange = { gName = it }, label = { Text("Group Name") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    if (gName.isNotBlank()) {
                        viewModel.saveContactGroup(ContactGroupEntity(name = gName.trim()))
                        gName = ""; showAddGroup = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddGroup = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsDashboardScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val total by viewModel.totalMessageCount.collectAsStateWithLifecycle()
    val unread by viewModel.unreadMessageCount.collectAsStateWithLifecycle()
    val receivedToday by viewModel.receivedTodayCount.collectAsStateWithLifecycle()
    val sentToday by viewModel.sentTodayCount.collectAsStateWithLifecycle()
    val categoryCounts by viewModel.categoryCounts.collectAsStateWithLifecycle()
    val topSenders by viewModel.topSenders.collectAsStateWithLifecycle()
    val followUps by viewModel.followUps.collectAsStateWithLifecycle()
    val storage by viewModel.storageStats.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Email Analytics") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "100% on-device local analytics calculated strictly from cached messages. Response trends are local estimates.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ApexMetricTile("Total Cached", total.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                ApexMetricTile("Unread", unread.toString(), ApexWarning, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ApexMetricTile("Received Today", receivedToday.toString(), ApexSuccess, Modifier.weight(1f))
                ApexMetricTile("Sent Today", sentToday.toString(), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ApexMetricTile("Pending Follow-Ups", followUps.count { !it.isCompleted }.toString(), ApexError, Modifier.weight(1f))
                ApexMetricTile("Attachments Used", EmailValidators.formatBytes(storage.attachmentBytes), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }

            ApexSectionLabel("Volume by Smart Category")
            if (categoryCounts.isEmpty()) {
                ApexEmptyState(Icons.Default.Analytics, "No Analytics Data Yet", "Sync your mailboxes to populate local category and sender insights.")
            } else {
                val maxCount = (categoryCounts.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        categoryCounts.take(8).forEach { cc ->
                            Column {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(cc.smartCategory, style = MaterialTheme.typography.labelLarge)
                                    Text("${cc.count}", style = MaterialTheme.typography.labelSmall)
                                }
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction = (cc.count.toFloat() / maxCount).coerceIn(0.05f, 1f))
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (topSenders.isNotEmpty()) {
                ApexSectionLabel("Most Frequent Senders")
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        topSenders.forEach { s ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.senderName, style = MaterialTheme.typography.titleSmall)
                                    Text(s.senderEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                ApexStatusPill("${s.count} msgs", MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
