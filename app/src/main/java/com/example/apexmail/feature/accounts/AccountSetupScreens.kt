package com.example.apexmail.feature.accounts

import androidx.browser.customtabs.CustomTabsIntent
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.apexmail.core.common.AccountClassification
import com.example.apexmail.core.common.ApexResult
import com.example.apexmail.core.common.AuthMethod
import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.common.IncomingProtocol
import com.example.apexmail.core.common.SecurityTransport
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.designsystem.AccountAvatar
import com.example.apexmail.core.designsystem.ApexAccentOptions
import com.example.apexmail.core.designsystem.ApexEmptyState
import com.example.apexmail.core.designsystem.ApexError
import com.example.apexmail.core.designsystem.ApexSectionLabel
import com.example.apexmail.core.designsystem.ApexStatusPill
import com.example.apexmail.core.designsystem.ApexSuccess
import com.example.apexmail.core.designsystem.ApexWarning
import com.example.apexmail.core.email.EmailProviderTemplate
import com.example.apexmail.core.email.ProviderCatalog
import com.example.apexmail.feature.AccountDraftInput
import com.example.apexmail.feature.ApexMailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderSelectionScreen(
    onBack: () -> Unit,
    onSelectProvider: (String) -> Unit
) {
    var protonNoticeProvider by remember { mutableStateOf<EmailProviderTemplate?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Select Email Provider") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    "Choose your provider for pre-configured TLS/OAuth2 settings, or pick Custom IMAP/POP3 for any domain.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
            }
            items(ProviderCatalog.ALL_PROVIDERS, key = { it.id }) { provider ->
                Card(
                    onClick = {
                        if (!provider.isDirectlySupported) {
                            protonNoticeProvider = provider
                        } else {
                            onSelectProvider(provider.id)
                        }
                    },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("provider_${provider.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccountAvatar(label = provider.name, colorHex = provider.accentHex, size = 44.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(provider.name, style = MaterialTheme.typography.titleMedium)
                                if (!provider.isDirectlySupported) {
                                    Spacer(Modifier.width(8.dp))
                                    ApexStatusPill("Info", ApexWarning)
                                }
                            }
                            Text(
                                provider.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ApexStatusPill(
                            text = if (provider.oauthType != null) "OAuth / IMAP" else provider.incomingProtocol.label,
                            color = Color(provider.accentHex)
                        )
                    }
                }
            }
        }
    }

    protonNoticeProvider?.let { p ->
        AlertDialog(
            onDismissRequest = { protonNoticeProvider = null },
            icon = { Icon(Icons.Default.Info, contentDescription = null, tint = ApexWarning) },
            title = { Text("${p.name} — Direct Mobile Access Notice") },
            text = { Text(p.unsupportedReason.orEmpty()) },
            confirmButton = {
                TextButton(onClick = { protonNoticeProvider = null }) {
                    Text("Understood")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountConfigurationScreen(
    providerId: String,
    viewModel: ApexMailViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val template = remember(providerId) { ProviderCatalog.findById(providerId) }
    val discovered by viewModel.discoveredConfig.collectAsStateWithLifecycle()
    val testResult by viewModel.connectionTestResult.collectAsStateWithLifecycle()
    val isTesting by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val oauthStatus by viewModel.oauthStatusMessage.collectAsStateWithLifecycle()
    val pendingOAuth by viewModel.pendingOAuthTokens.collectAsStateWithLifecycle()

    var input by remember(providerId) {
        mutableStateOf(
            AccountDraftInput(
                providerId = template.id,
                colorHex = template.accentHex,
                incomingProtocol = template.incomingProtocol,
                incomingHost = template.incomingHost,
                incomingPort = template.incomingPort,
                incomingSecurity = template.incomingSecurity,
                outgoingHost = template.outgoingHost,
                outgoingPort = template.outgoingPort,
                outgoingSecurity = template.outgoingSecurity,
                authMethod = template.preferredAuth
            )
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(discovered) {
        discovered?.let { d ->
            if (d.isDirectlySupported) {
                input = input.copy(
                    providerId = d.providerId,
                    incomingProtocol = d.incomingProtocol,
                    incomingHost = d.incomingHost.ifBlank { input.incomingHost },
                    incomingPort = d.incomingPort,
                    incomingSecurity = d.incomingSecurity,
                    outgoingHost = d.outgoingHost.ifBlank { input.outgoingHost },
                    outgoingPort = d.outgoingPort,
                    outgoingSecurity = d.outgoingSecurity,
                    authMethod = d.preferredAuth
                )
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configure ${template.name}") },
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.clearAccountWizardState()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(template.authAdvisory, style = MaterialTheme.typography.bodySmall)
                }
            }

            ApexSectionLabel("Account Identity")
            OutlinedTextField(
                value = input.emailAddress,
                onValueChange = { email ->
                    val domain = EmailValidators.extractDomain(email)
                    input = input.copy(
                        emailAddress = email,
                        incomingUsername = if (input.incomingUsername.isBlank() || input.incomingUsername == input.emailAddress) email else input.incomingUsername,
                        outgoingUsername = if (input.outgoingUsername.isBlank() || input.outgoingUsername == input.emailAddress) email else input.outgoingUsername,
                        incomingHost = if (template.id == "cpanel" && domain.isNotBlank()) "mail.$domain" else input.incomingHost,
                        outgoingHost = if (template.id == "cpanel" && domain.isNotBlank()) "mail.$domain" else input.outgoingHost
                    )
                },
                label = { Text("Email Address") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { viewModel.runAutoconfig(input.emailAddress) }) {
                        Icon(Icons.Default.Search, contentDescription = "Auto-discover settings")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("account_email_input")
            )

            discovered?.let { d ->
                Text(
                    text = "${d.source}: ${d.advisory}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (d.isDirectlySupported) ApexSuccess else ApexWarning
                )
            }

            OutlinedTextField(
                value = input.displayName,
                onValueChange = { input = input.copy(displayName = it) },
                label = { Text("Display Name (shown to recipients)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = input.nickname,
                onValueChange = { input = input.copy(nickname = it) },
                label = { Text("Account Nickname (optional, e.g. Work HQ)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountClassification.entries.forEach { cls ->
                    FilterChip(
                        selected = input.classification == cls,
                        onClick = { input = input.copy(classification = cls) },
                        label = { Text(cls.label) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Color:", style = MaterialTheme.typography.labelLarge)
                ApexAccentOptions.forEach { (hex, _) ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                if (input.colorHex == hex) 2.5.dp else 0.dp,
                                MaterialTheme.colorScheme.onBackground,
                                CircleShape
                            )
                            .clickable { input = input.copy(colorHex = hex) }
                    )
                }
            }

            ApexSectionLabel("Authentication")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (template.oauthType != null) {
                    FilterChip(
                        selected = input.authMethod == AuthMethod.OAUTH2_PKCE,
                        onClick = { input = input.copy(authMethod = AuthMethod.OAUTH2_PKCE) },
                        label = { Text("OAuth 2.0 PKCE") }
                    )
                }
                FilterChip(
                    selected = input.authMethod == AuthMethod.PASSWORD,
                    onClick = { input = input.copy(authMethod = AuthMethod.PASSWORD) },
                    label = { Text("Password / App Password") }
                )
            }

            if (input.authMethod == AuthMethod.OAUTH2_PKCE && template.oauthType != null) {
                OutlinedTextField(
                    value = input.oauthClientId,
                    onValueChange = { input = input.copy(oauthClientId = it) },
                    label = { Text("Public OAuth Client ID (optional if set in Secrets)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        when (val res = viewModel.startOAuthFlow(template.oauthType, input.emailAddress, input.oauthClientId)) {
                            is ApexResult.Success -> {
                                runCatching {
                                    CustomTabsIntent.Builder().build().launchUrl(context, res.data.authUri)
                                }.onFailure {
                                    viewModel.showMessage("Open browser failed: ${it.message}")
                                }
                            }
                            is ApexResult.Error -> viewModel.showMessage(res.message)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("oauth_sign_in_button")
                ) {
                    Icon(Icons.Default.Key, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign In with ${template.oauthType.displayName} (PKCE)")
                }
                oauthStatus?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (pendingOAuth != null) ApexSuccess else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                OutlinedTextField(
                    value = input.password,
                    onValueChange = { input = input.copy(password = it) },
                    label = { Text("Password or Provider App Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_password_input")
                )
            }

            ApexSectionLabel("Incoming Server Settings")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(IncomingProtocol.IMAP, IncomingProtocol.POP3, IncomingProtocol.GMAIL_API, IncomingProtocol.MICROSOFT_GRAPH).forEach { proto ->
                    FilterChip(
                        selected = input.incomingProtocol == proto,
                        onClick = {
                            val defaultPort = when {
                                proto == IncomingProtocol.POP3 -> 995
                                input.incomingSecurity == SecurityTransport.STARTTLS -> 143
                                else -> 993
                            }
                            input = input.copy(incomingProtocol = proto, incomingPort = defaultPort)
                        },
                        label = { Text(proto.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input.incomingHost,
                    onValueChange = { input = input.copy(incomingHost = it) },
                    label = { Text("Incoming Host") },
                    singleLine = true,
                    modifier = Modifier.weight(2f)
                )
                OutlinedTextField(
                    value = input.incomingPort.toString(),
                    onValueChange = { v -> v.toIntOrNull()?.let { input = input.copy(incomingPort = it) } },
                    label = { Text("Port") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecurityTransport.entries.forEach { sec ->
                    FilterChip(
                        selected = input.incomingSecurity == sec,
                        onClick = {
                            val port = when {
                                input.incomingProtocol == IncomingProtocol.POP3 -> 995
                                sec == SecurityTransport.STARTTLS -> 143
                                else -> 993
                            }
                            input = input.copy(incomingSecurity = sec, incomingPort = port)
                        },
                        label = { Text(sec.label) }
                    )
                }
            }

            ApexSectionLabel("Outgoing SMTP Server Settings")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input.outgoingHost,
                    onValueChange = { input = input.copy(outgoingHost = it) },
                    label = { Text("SMTP Host") },
                    singleLine = true,
                    modifier = Modifier.weight(2f)
                )
                OutlinedTextField(
                    value = input.outgoingPort.toString(),
                    onValueChange = { v -> v.toIntOrNull()?.let { input = input.copy(outgoingPort = it) } },
                    label = { Text("Port") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecurityTransport.entries.forEach { sec ->
                    FilterChip(
                        selected = input.outgoingSecurity == sec,
                        onClick = {
                            input = input.copy(
                                outgoingSecurity = sec,
                                outgoingPort = if (sec == SecurityTransport.STARTTLS) 587 else 465
                            )
                        },
                        label = { Text(sec.label) }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Use incoming credentials for SMTP", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = input.useIncomingForSmtp,
                    onCheckedChange = { input = input.copy(useIncomingForSmtp = it) }
                )
            }
            if (!input.useIncomingForSmtp) {
                OutlinedTextField(
                    value = input.outgoingUsername,
                    onValueChange = { input = input.copy(outgoingUsername = it) },
                    label = { Text("SMTP Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = input.smtpPassword,
                    onValueChange = { input = input.copy(smtpPassword = it) },
                    label = { Text("SMTP Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = input.replyTo,
                onValueChange = { input = input.copy(replyTo = it) },
                label = { Text("Reply-To Address (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Live Connection Test Card
            OutlinedButton(
                onClick = {
                    if (!EmailValidators.isValidEmail(input.emailAddress)) {
                        validationError = "Enter a valid email address first."
                    } else {
                        validationError = null
                        viewModel.testAccountSettings(input)
                    }
                },
                enabled = !isTesting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("test_connection_button")
            ) {
                if (isTesting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Testing Incoming & Outgoing Servers...")
                } else {
                    Icon(Icons.Default.NetworkCheck, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Test Incoming & Outgoing Connection")
                }
            }

            testResult?.let { res ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ConnectionStatusRow("Incoming", res.incomingSuccess, res.incomingDetails)
                        ConnectionStatusRow("Outgoing", res.outgoingSuccess, res.outgoingDetails)
                        if (res.detectedCapabilities.isNotEmpty()) {
                            Text(
                                "Capabilities: ${res.detectedCapabilities.take(8).joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            validationError?.let { err ->
                Text(err, color = ApexError, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    when {
                        !EmailValidators.isValidEmail(input.emailAddress) ->
                            validationError = "Please enter a valid email address."
                        input.incomingHost.isBlank() || input.outgoingHost.isBlank() ->
                            validationError = "Incoming and outgoing server hostnames are required."
                        else -> {
                            validationError = null
                            viewModel.saveAccount(input) { onSaved() }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_account_button")
            ) {
                Text("Save Account Securely")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ConnectionStatusRow(label: String, ok: Boolean, details: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Error,
            contentDescription = null,
            tint = if (ok) ApexSuccess else ApexError,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text("$label: ${if (ok) "Verified" else "Failed"}", style = MaterialTheme.typography.labelLarge, color = if (ok) ApexSuccess else ApexError)
            Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountManagementScreen(
    viewModel: ApexMailViewModel,
    onBack: () -> Unit,
    onAddAccount: () -> Unit
) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    var confirmRemoveAccount by remember { mutableStateOf<EmailAccountEntity?>(null) }
    var identityAccount by remember { mutableStateOf<EmailAccountEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Manage Accounts") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onAddAccount, modifier = Modifier.testTag("manage_add_account_button")) {
                        Icon(Icons.Default.Add, contentDescription = "Add Account")
                    }
                }
            )
        }
    ) { padding ->
        if (accounts.isEmpty()) {
            ApexEmptyState(
                icon = Icons.Default.Key,
                title = "No Email Accounts Connected",
                subtitle = "Connect personal or business accounts via OAuth 2.0 PKCE, IMAP/SMTP, or POP3.",
                actionLabel = "Add Account",
                onAction = onAddAccount,
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(accounts, key = { it.id }) { account ->
                    val caps = viewModel.capabilitiesFor(account)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AccountAvatar(account.displayName, account.colorHex, size = 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(account.nickname.ifBlank { account.displayName }, style = MaterialTheme.typography.titleMedium)
                                    Text(account.emailAddress, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        ApexStatusPill(account.classification, Color(account.colorHex))
                                        ApexStatusPill(account.incomingProtocol, MaterialTheme.colorScheme.secondary)
                                        if (account.isDefaultSending) ApexStatusPill("Default", ApexSuccess)
                                        if (account.requiresReauth) ApexStatusPill("Reauth Needed", ApexError)
                                    }
                                }
                                Switch(
                                    checked = account.isEnabled,
                                    onCheckedChange = { viewModel.toggleAccountEnabled(account) }
                                )
                            }

                            if (!caps.supportsRemoteFolders) {
                                Text(
                                    "POP3 account: remote folders & server flag sync are disabled automatically.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ApexWarning
                                )
                            }

                            account.lastSyncError?.let { err ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = ApexWarning, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(err, style = MaterialTheme.typography.bodySmall, color = ApexWarning)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(onClick = { viewModel.syncAccountNow(account.id) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sync")
                                }
                                OutlinedButton(onClick = { viewModel.setDefaultSendingAccount(account.id) }, modifier = Modifier.weight(1f)) {
                                    Text("Set Default")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextButton(onClick = { identityAccount = account }) { Text("Aliases") }
                                TextButton(onClick = { viewModel.clearAccountCache(account.id) }) { Text("Clear Cache") }
                                TextButton(onClick = { viewModel.resetAccountSync(account.id) }) { Text("Reset Sync") }
                                Spacer(Modifier.weight(1f))
                                IconButton(onClick = { confirmRemoveAccount = account }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove Account", tint = ApexError)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmRemoveAccount?.let { acc ->
        AlertDialog(
            onDismissRequest = { confirmRemoveAccount = null },
            title = { Text("Remove ${acc.emailAddress}?") },
            text = {
                Text("This permanently deletes local encrypted credentials and cached data from this device. Emails on your remote server will NOT be deleted.")
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.removeAccount(acc.id)
                    confirmRemoveAccount = null
                }) { Text("Remove Locally") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveAccount = null }) { Text("Cancel") }
            }
        )
    }

    identityAccount?.let { acc ->
        var aliasName by remember { mutableStateOf("") }
        var aliasEmail by remember { mutableStateOf("") }
        var aliasReplyTo by remember { mutableStateOf("") }
        val identities by viewModel.observeIdentities(acc.id).collectAsStateWithLifecycle(emptyList())

        AlertDialog(
            onDismissRequest = { identityAccount = null },
            title = { Text("Sending Identities — ${acc.emailAddress}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    identities.forEach { id ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(id.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(id.emailAddress, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { viewModel.deleteAccountIdentity(id.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete alias", tint = ApexError)
                            }
                        }
                    }
                    OutlinedTextField(value = aliasName, onValueChange = { aliasName = it }, label = { Text("Display Name") }, singleLine = true)
                    OutlinedTextField(value = aliasEmail, onValueChange = { aliasEmail = it }, label = { Text("Authorized Alias Email") }, singleLine = true)
                    OutlinedTextField(value = aliasReplyTo, onValueChange = { aliasReplyTo = it }, label = { Text("Reply-To (Optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (EmailValidators.isValidEmail(aliasEmail)) {
                            viewModel.addAccountIdentity(acc.id, aliasName.ifBlank { acc.displayName }, aliasEmail, aliasReplyTo)
                            aliasName = ""; aliasEmail = ""; aliasReplyTo = ""
                        }
                    }
                ) { Text("Add Alias") }
            },
            dismissButton = {
                TextButton(onClick = { identityAccount = null }) { Text("Done") }
            }
        )
    }
}
