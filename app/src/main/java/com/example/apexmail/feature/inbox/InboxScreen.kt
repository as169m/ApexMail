package com.example.apexmail.feature.inbox

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.LabelImportant
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.apexmail.core.common.EmailValidators
import com.example.apexmail.core.common.InboxDensity
import com.example.apexmail.core.common.MailboxFilter
import com.example.apexmail.core.common.SmartCategory
import com.example.apexmail.core.database.EmailAccountEntity
import com.example.apexmail.core.database.EmailMessageEntity
import com.example.apexmail.core.designsystem.AccountAvatar
import com.example.apexmail.core.designsystem.ApexEmptyState
import com.example.apexmail.core.designsystem.ApexError
import com.example.apexmail.core.designsystem.ApexSuccess
import com.example.apexmail.core.designsystem.ApexWarning
import com.example.apexmail.feature.ApexMailViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun UnifiedInboxScreen(
    viewModel: ApexMailViewModel,
    onOpenDrawer: () -> Unit,
    onOpenMessage: (Long) -> Unit,
    onCompose: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenDraft: (Long) -> Unit,
    onOpenOutbox: () -> Unit,
    onOpenScheduled: () -> Unit
) {
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val messages by viewModel.inboxMessages.collectAsStateWithLifecycle()
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val selectedAccountId by viewModel.selectedAccountId.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedMessageIds.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    val accountMap = accounts.associateBy { it.id }
    val titleText = when {
        selectedAccountId != null -> accountMap[selectedAccountId]?.let { it.nickname.ifBlank { it.emailAddress } } ?: "Account Inbox"
        else -> activeFilter.label
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectedIds.isNotEmpty()) {
                TopAppBar(
                    title = { Text("${selectedIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { viewModel.clearSelection() }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.markRead(selectedIds.toList(), true) }) {
                            Icon(Icons.Default.MarkEmailRead, contentDescription = "Mark read")
                        }
                        IconButton(onClick = { viewModel.markRead(selectedIds.toList(), false) }) {
                            Icon(Icons.Default.MarkEmailUnread, contentDescription = "Mark unread")
                        }
                        IconButton(onClick = { viewModel.archiveMessages(selectedIds.toList()) }) {
                            Icon(Icons.Default.Archive, contentDescription = "Archive")
                        }
                        IconButton(onClick = { viewModel.moveToTrash(selectedIds.toList()) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(titleText, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (syncState.isSyncing) {
                                Text(syncState.statusMessage, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            } else if (accounts.isNotEmpty()) {
                                Text("${accounts.count { it.isEnabled }} active account(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onOpenDrawer, modifier = Modifier.testTag("open_drawer_button")) {
                            Icon(Icons.Default.Menu, contentDescription = "Open navigation drawer")
                        }
                    },
                    actions = {
                        IconButton(onClick = { viewModel.syncAllNow() }, modifier = Modifier.testTag("sync_now_button")) {
                            Icon(Icons.Default.Refresh, contentDescription = "Synchronize accounts")
                        }
                    }
                )
            }

            if (syncState.isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Quick account & smart category strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { viewModel.selectCategory(null) },
                        label = { Text("All") }
                    )
                }
                items(
                    listOf(
                        SmartCategory.PRIMARY,
                        SmartCategory.BUSINESS,
                        SmartCategory.FINANCE,
                        SmartCategory.INVOICES,
                        SmartCategory.SECURITY_ALERTS,
                        SmartCategory.OTP,
                        SmartCategory.TRAVEL,
                        SmartCategory.UPDATES,
                        SmartCategory.PROMOTIONS
                    )
                ) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { viewModel.selectCategory(cat) },
                        label = { Text(cat.label) }
                    )
                }
            }

            if (activeFilter == MailboxFilter.DRAFTS) {
                if (drafts.isEmpty()) {
                    ApexEmptyState(
                        icon = Icons.Default.Edit,
                        title = "No Saved Drafts",
                        subtitle = "Drafts autosave automatically while you compose.",
                        actionLabel = "Compose Email",
                        onAction = onCompose
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(drafts, key = { it.id }) { draft ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(onClick = { onOpenDraft(draft.id) }),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("DRAFT · ${draft.toRecipients.ifBlank { "(No recipients)" }}", style = MaterialTheme.typography.labelLarge, color = ApexWarning)
                                        Text(EmailValidators.formatTimestampShort(draft.updatedAt), style = MaterialTheme.typography.labelSmall)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(draft.subject.ifBlank { "(No Subject)" }, style = MaterialTheme.typography.titleMedium)
                                    Text(draft.bodyPlain.take(110), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                        }
                    }
                }
            } else if (activeFilter == MailboxFilter.OUTBOX) {
                ApexEmptyState(
                    icon = Icons.Default.Inbox,
                    title = "Dedicated Outbox View",
                    subtitle = "Manage pending, failed, and retryable outgoing emails.",
                    actionLabel = "Open Outbox",
                    onAction = onOpenOutbox
                )
            } else if (activeFilter == MailboxFilter.SCHEDULED) {
                ApexEmptyState(
                    icon = Icons.Default.Inbox,
                    title = "Scheduled Emails",
                    subtitle = "View, reschedule, or send queued scheduled messages immediately.",
                    actionLabel = "Open Scheduled Queue",
                    onAction = onOpenScheduled
                )
            } else {
                PullToRefreshBox(
                    isRefreshing = syncState.isSyncing,
                    onRefresh = { viewModel.syncAllNow() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (accounts.isEmpty()) {
                        ApexEmptyState(
                            icon = Icons.Default.Inbox,
                            title = "Connect Your First Mailbox",
                            subtitle = "Add Gmail, Outlook, Microsoft 365, Yahoo, iCloud, Zoho, or custom IMAP/POP3 accounts to start syncing.",
                            actionLabel = "Add Email Account",
                            onAction = onAddAccount,
                            modifier = Modifier.testTag("empty_add_account_cta")
                        )
                    } else if (messages.isEmpty()) {
                        ApexEmptyState(
                            icon = Icons.Default.Inbox,
                            title = "Nothing in $titleText",
                            subtitle = "Pull down to synchronize with your mail servers or compose a new email.",
                            actionLabel = "Sync Now",
                            onAction = { viewModel.syncAllNow() }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 88.dp)
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                val account = accountMap[msg.accountId]
                                val isSelected = msg.id in selectedIds
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = { value ->
                                        when (value) {
                                            SwipeToDismissBoxValue.StartToEnd -> {
                                                viewModel.archiveMessages(listOf(msg.id)); true
                                            }
                                            SwipeToDismissBoxValue.EndToStart -> {
                                                viewModel.moveToTrash(listOf(msg.id)); true
                                            }
                                            else -> false
                                        }
                                    }
                                )
                                SwipeToDismissBox(
                                    state = dismissState,
                                    backgroundContent = {
                                        val isStart = dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(if (isStart) ApexSuccess.copy(alpha = 0.2f) else ApexError.copy(alpha = 0.2f))
                                                .padding(horizontal = 24.dp),
                                            contentAlignment = if (isStart) Alignment.CenterStart else Alignment.CenterEnd
                                        ) {
                                            Icon(
                                                imageVector = if (isStart) Icons.Default.Archive else Icons.Default.Delete,
                                                contentDescription = null,
                                                tint = if (isStart) ApexSuccess else ApexError
                                            )
                                        }
                                    }
                                ) {
                                    EmailListRow(
                                        message = msg,
                                        account = account,
                                        isSelected = isSelected,
                                        compact = prefs.inboxDensity == InboxDensity.COMPACT,
                                        onClick = {
                                            if (selectedIds.isNotEmpty()) viewModel.toggleMessageSelection(msg.id)
                                            else {
                                                if (!msg.isRead) viewModel.markRead(listOf(msg.id), true)
                                                onOpenMessage(msg.id)
                                            }
                                        },
                                        onLongClick = { viewModel.toggleMessageSelection(msg.id) },
                                        onToggleStar = { viewModel.toggleStar(msg) }
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onCompose,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("compose_fab")
        ) {
            Icon(Icons.Default.Edit, contentDescription = "Compose new email")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmailListRow(
    message: EmailMessageEntity,
    account: EmailAccountEntity?,
    isSelected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleStar: () -> Unit
) {
    val accountColor = Color(account?.colorHex ?: 0xFF2563EB)
    val rowBg = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        !message.isRead -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.background
    }
    val verticalPad = if (compact) 10.dp else 14.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = verticalPad),
        verticalAlignment = Alignment.Top
    ) {
        // Account color edge indicator
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(if (compact) 40.dp else 54.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(accountColor)
        )
        Spacer(Modifier.width(10.dp))

        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = Color.White)
            }
        } else {
            AccountAvatar(
                label = message.senderName.ifBlank { message.senderEmail },
                colorHex = account?.colorHex ?: 0xFF2563EB,
                size = if (compact) 36.dp else 42.dp
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (!message.isRead) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = message.senderName.ifBlank { message.senderEmail },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (!message.isRead) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (message.threadMessageCount > 1) {
                    Text(
                        text = "${message.threadMessageCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
                Text(
                    text = EmailValidators.formatTimestampShort(message.receivedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (!message.isRead) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (message.isHighPriority) {
                    Icon(Icons.Default.PriorityHigh, contentDescription = "High priority", tint = ApexError, modifier = Modifier.size(15.dp))
                }
                if (message.isImportant) {
                    Icon(Icons.Default.LabelImportant, contentDescription = "Important", tint = ApexWarning, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = message.subject,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (!message.isRead) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!compact) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = message.preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (account != null) {
                    Text(
                        text = account.nickname.ifBlank { account.emailAddress },
                        style = MaterialTheme.typography.labelSmall,
                        color = accountColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                if (message.hasAttachments) {
                    Icon(Icons.Default.AttachFile, contentDescription = "Has attachments", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onToggleStar,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (message.isStarred) Icons.Default.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Toggle star",
                        tint = if (message.isStarred) ApexWarning else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
