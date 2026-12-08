package com.example.apexmail.feature.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.apexmail.core.backup.RestoreSelection
import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.common.InboxDensity
import com.example.apexmail.core.common.SyncWindowDays
import com.example.apexmail.core.common.ThemeMode
import com.example.apexmail.core.designsystem.ApexAccentOptions
import com.example.apexmail.core.designsystem.ApexError
import com.example.apexmail.core.designsystem.ApexMetricTile
import com.example.apexmail.core.designsystem.ApexSectionLabel
import com.example.apexmail.core.designsystem.ApexStatusPill
import com.example.apexmail.core.designsystem.ApexSuccess
import com.example.apexmail.core.designsystem.ApexWarning
import com.example.apexmail.core.designsystem.JetBrainsMonoFont
import com.example.apexmail.feature.ApexMailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHubScreen(
    onNavigate: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Settings") })
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val entries = listOf(
                Triple("accounts", Icons.Default.AccountCircle, "Manage Accounts" to "Add, test, reauthenticate, aliases, remove"),
                Triple("settings_general", Icons.Default.Tune, "General & Appearance" to "Theme, AMOLED black, accent, density, swipe"),
                Triple("settings_sync", Icons.Default.Sync, "Synchronization" to "Sync window, background frequency, WorkManager"),
                Triple("settings_notifications", Icons.Default.Notifications, "Notifications" to "Quiet hours, VIP senders, privacy masking"),
                Triple("settings_security", Icons.Default.Security, "Security & Privacy" to "Biometrics, PIN lock, screenshot block, blocked senders"),
                Triple("settings_storage", Icons.Default.Storage, "Storage Management" to "Database & attachment cache usage and cleanup"),
                Triple("settings_backup", Icons.Default.Backup, "Backup & Restore" to "Password-encrypted export & selective restore"),
                Triple("settings_diagnostics", Icons.Default.BugReport, "Diagnostics & Connection Logs" to "Health checks, pending ops, sanitized logs"),
                Triple("settings_help", Icons.AutoMirrored.Filled.Help, "Help, Support & About" to "Provider guides, Proton info, privacy & version")
            )
            items(entries) { (route, icon, titlePair) ->
                SettingsRowCard(icon = icon, title = titlePair.first, subtitle = titlePair.second, onClick = { onNavigate(route) }, tag = "settings_item_$route")
            }
        }
    }
}

@Composable
private fun SettingsRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String = ""
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneralSettingsScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("General & Appearance") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ApexSectionLabel("Theme Mode")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { m ->
                    FilterChip(selected = prefs.themeMode == m, onClick = { viewModel.setThemeMode(m) }, label = { Text(m.label, style = MaterialTheme.typography.labelSmall) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Dynamic Material You Colors (Android 12+)", modifier = Modifier.weight(1f))
                Switch(checked = prefs.dynamicColor, onCheckedChange = { viewModel.setDynamicColor(it) })
            }
            ApexSectionLabel("Accent Color")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ApexAccentOptions.forEach { (hex, _) ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(if (prefs.accentColorHex == hex) 3.dp else 0.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                            .clickable { viewModel.setAccentColor(hex) }
                    )
                }
            }
            ApexSectionLabel("Inbox Layout Density")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InboxDensity.entries.forEach { d ->
                    FilterChip(selected = prefs.inboxDensity == d, onClick = { viewModel.setInboxDensity(d) }, label = { Text(d.label) })
                }
            }
            Text("Font Scale: ${"%.0f".format(prefs.fontScale * 100)}%", style = MaterialTheme.typography.titleSmall)
            Slider(value = prefs.fontScale, onValueChange = { viewModel.setFontScale(it) }, valueRange = 0.85f..1.3f)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Block Remote Tracking Images", style = MaterialTheme.typography.titleSmall)
                    Text("Prevents invisible tracking pixels by default", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.blockRemoteImages, onCheckedChange = { viewModel.setBlockRemoteImages(it) })
            }
            Text("Delayed-Send Undo Window: ${prefs.undoSendSeconds}s", style = MaterialTheme.typography.titleSmall)
            Slider(value = prefs.undoSendSeconds.toFloat(), onValueChange = { viewModel.setUndoSendSeconds(it.toInt()) }, valueRange = 0f..30f)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncSettingsScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(title = { Text("Synchronization Settings") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ApexSectionLabel("Background Sync Frequency (WorkManager)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15 to "15m", 30 to "30m", 60 to "1h", 180 to "3h").forEach { (min, lbl) ->
                    FilterChip(
                        selected = prefs.defaultSyncIntervalMinutes == min,
                        onClick = { viewModel.setSyncPreferences(min, prefs.defaultSyncWindowDays) },
                        label = { Text(lbl) }
                    )
                }
            }
            ApexSectionLabel("Synchronization Window")
            SyncWindowDays.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { w ->
                        FilterChip(
                            selected = prefs.defaultSyncWindowDays == w.days,
                            onClick = { viewModel.setSyncPreferences(prefs.defaultSyncIntervalMinutes, w.days) },
                            label = { Text(w.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Text(
                    "Android Doze Mode & Background Policy: Periodic sync respects battery optimization and network constraints. Instant push delivery cannot be guaranteed for every IMAP/POP3 provider.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(14.dp)
                )
            }
            Button(onClick = { viewModel.syncAllNow() }, modifier = Modifier.fillMaxWidth()) { Text("Synchronize All Accounts Now") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val vips by viewModel.vipSenders.collectAsStateWithLifecycle()
    var newVipEmail by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Notification Settings") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Hide Sensitive Previews", style = MaterialTheme.typography.titleSmall)
                    Text("Mask sender & subject on lock screen notifications", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.hideNotificationPreviews, onCheckedChange = { viewModel.setHideNotificationPreviews(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Silence Promotional Emails", style = MaterialTheme.typography.titleSmall)
                    Text("Skip alerts for messages classified as Promotions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.disablePromotionalNotifications, onCheckedChange = { viewModel.setDisablePromoNotifications(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Quiet Hours (${prefs.quietHoursStartHour}:00 – ${prefs.quietHoursEndHour}:00)", style = MaterialTheme.typography.titleSmall)
                    Text("Non-VIP notifications stay silent during quiet hours", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.quietHoursEnabled, onCheckedChange = { viewModel.setQuietHours(it, 22, 7) })
            }
            ApexSectionLabel("VIP Senders (${vips.size})")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = newVipEmail, onValueChange = { newVipEmail = it }, label = { Text("Add VIP Email") }, singleLine = true, modifier = Modifier.weight(1f))
                Button(onClick = {
                    if (EmailValidators.isValidEmail(newVipEmail)) {
                        viewModel.toggleVipSender(newVipEmail.trim(), newVipEmail.substringBefore('@'))
                        newVipEmail = ""
                    }
                }) { Text("Add") }
            }
            vips.forEach { vip ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(vip.emailAddress, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.toggleVipSender(vip.emailAddress, vip.displayName) }) { Text("Remove") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuritySettingsScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedSenders.collectAsStateWithLifecycle()
    var pinInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Security & Privacy") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = ApexSuccess.copy(alpha = 0.12f)), shape = RoundedCornerShape(14.dp)) {
                Text(
                    "Active Hardening: Android Keystore AES-256-GCM Vault · Strict TLS Certificate Validation · Zero Cleartext Downgrade · Sandboxed HTML Reader (JS Disabled) · Credential Log Redaction.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(14.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Biometric App Lock", style = MaterialTheme.typography.titleSmall)
                    Text("Fingerprint or Face unlock required on launch", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = prefs.biometricLockEnabled, onCheckedChange = { viewModel.setBiometricLock(it) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Screenshot Protection (FLAG_SECURE)", style = MaterialTheme.typography.titleSmall)
                    Text("Blocks screenshots and recent-apps thumbnail capture", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = prefs.screenshotProtection, onCheckedChange = { viewModel.setScreenshotProtection(it) })
            }
            ApexSectionLabel("PIN Application Lock")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter(Char::isDigit).take(8) },
                    label = { Text("Set 4–8 Digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = { viewModel.setPin(pinInput); pinInput = "" }, enabled = pinInput.length >= 4) { Text("Set PIN") }
            }
            if (prefs.pinLockEnabled) {
                OutlinedButton(onClick = { viewModel.clearPin() }) { Text("Disable PIN Lock") }
            }
            ApexSectionLabel("Blocked Senders (${blocked.size})")
            blocked.forEach { b ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(b.emailAddress, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.unblockSender(b.emailAddress) }) { Text("Unblock") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageManagementScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val stats by viewModel.storageStats.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Storage Management") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ApexMetricTile("Total App Storage", EmailValidators.formatBytes(stats.totalBytes), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                ApexMetricTile("SQLite Database", EmailValidators.formatBytes(stats.databaseBytes), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ApexMetricTile("Attachments", EmailValidators.formatBytes(stats.attachmentBytes), ApexWarning, Modifier.weight(1f))
                ApexMetricTile("Image & Temp Cache", EmailValidators.formatBytes(stats.imageCacheBytes), ApexSuccess, Modifier.weight(1f))
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Text(
                    "Local cache cleanup NEVER deletes emails from your remote mail servers.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Download attachments on Wi-Fi only", modifier = Modifier.weight(1f))
                Switch(checked = prefs.wifiOnlyAttachments, onCheckedChange = { viewModel.setWifiOnlyAttachments(it) })
            }
            OutlinedButton(onClick = { viewModel.clearImageCache() }, modifier = Modifier.fillMaxWidth()) { Text("Clear Image & Temp Cache") }
            OutlinedButton(onClick = { viewModel.clearAttachmentCache() }, modifier = Modifier.fillMaxWidth()) { Text("Clear Downloaded Attachments") }
            OutlinedButton(onClick = { viewModel.clearOldCachedEmails(prefs.autoCleanupDays) }, modifier = Modifier.fillMaxWidth()) { Text("Purge Cached Emails Older Than ${prefs.autoCleanupDays} Days") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val preview by viewModel.backupPreview.collectAsStateWithLifecycle()
    var backupPassword by remember { mutableStateOf("") }
    var restorePassword by remember { mutableStateOf("") }
    var selection by remember { mutableStateOf(RestoreSelection()) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                viewModel.inspectBackupContent(json, restorePassword.ifBlank { null })
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Backup & Restore") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = ApexWarning.copy(alpha = 0.12f))) {
                Text(
                    "Zero-Secret Policy: Passwords, OAuth refresh tokens, and Android Keystore keys are NEVER included in portable backups. Restored accounts require reauthentication.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
            ApexSectionLabel("Create Encrypted Backup")
            OutlinedTextField(
                value = backupPassword,
                onValueChange = { backupPassword = it },
                label = { Text("Backup Encryption Password (recommended)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    viewModel.exportBackupToFile(context, backupPassword.ifBlank { null }) { file ->
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }, "Save / Share Apex Mail Backup"))
                    }
                },
                modifier = Modifier.fillMaxWidth().testTag("export_backup_button")
            ) {
                Text("Export Verified Backup")
            }

            ApexSectionLabel("Restore From Backup")
            OutlinedTextField(
                value = restorePassword,
                onValueChange = { restorePassword = it },
                label = { Text("Password (if backup is encrypted)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text("Select Backup File & Verify SHA-256")
            }

            preview?.let { p ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Restore Preview (Format v${p.formatVersion})", style = MaterialTheme.typography.titleMedium)
                        RestoreToggleRow("Accounts (${p.accounts.size})", selection.restoreAccounts) { selection = selection.copy(restoreAccounts = it) }
                        RestoreToggleRow("Templates (${p.templates.size})", selection.restoreTemplates) { selection = selection.copy(restoreTemplates = it) }
                        RestoreToggleRow("Signatures (${p.signatures.size})", selection.restoreSignatures) { selection = selection.copy(restoreSignatures = it) }
                        RestoreToggleRow("Rules (${p.rules.size})", selection.restoreRules) { selection = selection.copy(restoreRules = it) }
                        RestoreToggleRow("Contacts (${p.contacts.size})", selection.restoreContacts) { selection = selection.copy(restoreContacts = it) }
                        RestoreToggleRow("Tasks, Reminders & Follow-Ups", selection.restoreTasksAndReminders) { selection = selection.copy(restoreTasksAndReminders = it) }
                        Button(onClick = { viewModel.applyRestore(selection) }, modifier = Modifier.fillMaxWidth()) { Text("Apply Selective Restore") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RestoreToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(viewModel: ApexMailViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val pendingOps by viewModel.pendingOperations.collectAsStateWithLifecycle()
    val outbox by viewModel.outbox.collectAsStateWithLifecycle()
    val logs by viewModel.syncLogs.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Diagnostics & Logs") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = {
                        val report = viewModel.buildSanitizedDiagnosticsReport()
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, report)
                        }, "Export Sanitized Diagnostic Report"))
                    }) { Icon(Icons.Default.Share, contentDescription = "Export diagnostic report") }
                }
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ApexMetricTile("Pending Ops", pendingOps.size.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    ApexMetricTile("Outbox Queue", outbox.size.toString(), if (outbox.isEmpty()) ApexSuccess else ApexWarning, Modifier.weight(1f))
                }
            }
            item { ApexSectionLabel("Account Connection Health") }
            items(accounts, key = { "diag_${it.id}" }) { acc ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(acc.emailAddress, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            ApexStatusPill(
                                if (acc.lastSyncError == null) "Healthy" else "Attention",
                                if (acc.lastSyncError == null) ApexSuccess else ApexError
                            )
                        }
                        Text(
                            "Last sync: ${if (acc.lastSyncedAt > 0) EmailValidators.formatTimestampFull(acc.lastSyncedAt) else "Never"}",
                            style = MaterialTheme.typography.labelSmall
                        )
                        acc.lastSyncError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ApexError) }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ApexSectionLabel("Sanitized Event Logs", Modifier.weight(1f))
                    TextButton(onClick = { viewModel.clearSyncLogs() }) { Text("Clear Logs") }
                }
            }
            items(logs, key = { it.id }) { l ->
                Text(
                    text = "[${l.level}/${l.category}] ${l.message}",
                    fontFamily = JetBrainsMonoFont,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (l.level) {
                        "ERROR" -> ApexError
                        "WARN" -> ApexWarning
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpAboutScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Help, Support & About") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Apex Mail v1.0.0", style = MaterialTheme.typography.titleLarge)
                    }
                    Text("Unified Personal & Business Email Client", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Direct IMAP4rev1 / SMTP / POP3 / Gmail API / Microsoft Graph architecture with zero proprietary relay servers.", style = MaterialTheme.typography.bodySmall)
                }
            }
            ApexSectionLabel("Provider Limitations & Notes")
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Proton Mail", style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.proton_notice), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Scheduled Sending", style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.scheduled_send_caveat), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("App Passwords & OAuth 2.0", style = MaterialTheme.typography.titleSmall)
                    Text("Gmail, Yahoo, iCloud, and AOL require OAuth 2.0 PKCE or provider-generated App Passwords when 2FA is active. Microsoft 365 requires OAuth 2.0 modern auth.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
