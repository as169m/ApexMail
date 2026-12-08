package com.example.apexmail.feature

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AllInbox
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Drafts
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.LabelImportant
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Outbox
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.apexmail.core.common.MailboxFilter
import com.example.apexmail.core.designsystem.AccountAvatar
import com.example.apexmail.core.designsystem.ApexSectionLabel
import com.example.apexmail.feature.accounts.AccountConfigurationScreen
import com.example.apexmail.feature.accounts.AccountManagementScreen
import com.example.apexmail.feature.accounts.ProviderSelectionScreen
import com.example.apexmail.feature.compose.ComposeEmailScreen
import com.example.apexmail.feature.inbox.UnifiedInboxScreen
import com.example.apexmail.feature.message.EmailDetailScreen
import com.example.apexmail.feature.onboarding.AppLockScreen
import com.example.apexmail.feature.onboarding.OnboardingScreen
import com.example.apexmail.feature.productivity.AnalyticsDashboardScreen
import com.example.apexmail.feature.productivity.CalendarRemindersScreen
import com.example.apexmail.feature.productivity.ContactsScreen
import com.example.apexmail.feature.productivity.FollowUpTrackerScreen
import com.example.apexmail.feature.productivity.RulesScreen
import com.example.apexmail.feature.productivity.SignaturesScreen
import com.example.apexmail.feature.productivity.TasksScreen
import com.example.apexmail.feature.productivity.TemplatesScreen
import com.example.apexmail.feature.search.AdvancedSearchScreen
import com.example.apexmail.feature.search.AttachmentManagerScreen
import com.example.apexmail.feature.search.FolderManagerScreen
import com.example.apexmail.feature.search.OutboxScreen
import com.example.apexmail.feature.search.ScheduledEmailsScreen
import com.example.apexmail.feature.settings.BackupRestoreScreen
import com.example.apexmail.feature.settings.DiagnosticsScreen
import com.example.apexmail.feature.settings.GeneralSettingsScreen
import com.example.apexmail.feature.settings.HelpAboutScreen
import com.example.apexmail.feature.settings.NotificationSettingsScreen
import com.example.apexmail.feature.settings.SecuritySettingsScreen
import com.example.apexmail.feature.settings.SettingsHubScreen
import com.example.apexmail.feature.settings.StorageManagementScreen
import com.example.apexmail.feature.settings.SyncSettingsScreen
import kotlinx.coroutines.launch

object ApexRoutes {
    const val MAIL = "mail"
    const val SEARCH = "search"
    const val TASKS = "tasks"
    const val CALENDAR = "calendar"
    const val SETTINGS = "settings"
    const val PROVIDERS = "providers"
    const val CONFIG_ACCOUNT = "config_account/{providerId}"
    const val ACCOUNTS = "accounts"
    const val DETAIL = "detail/{messageId}"
    const val COMPOSE = "compose?replyId={replyId}&mode={mode}&draftId={draftId}&to={to}&subject={subject}"
    const val OUTBOX = "outbox"
    const val SCHEDULED = "scheduled"
    const val FOLDERS = "folders"
    const val ATTACHMENTS = "attachments"
    const val CONTACTS = "contacts"
    const val TEMPLATES = "templates"
    const val SIGNATURES = "signatures"
    const val RULES = "rules"
    const val FOLLOWUP = "followup"
    const val ANALYTICS = "analytics"
    const val SETTINGS_GENERAL = "settings_general"
    const val SETTINGS_SYNC = "settings_sync"
    const val SETTINGS_NOTIFICATIONS = "settings_notifications"
    const val SETTINGS_SECURITY = "settings_security"
    const val SETTINGS_STORAGE = "settings_storage"
    const val SETTINGS_BACKUP = "settings_backup"
    const val SETTINGS_DIAGNOSTICS = "settings_diagnostics"
    const val SETTINGS_HELP = "settings_help"
}

@Composable
fun ApexMailRoot(
    viewModel: ApexMailViewModel,
    onRequestBiometric: () -> Unit,
    externalComposeRequest: Triple<String, String, String>? = null,
    onConsumeExternalCompose: () -> Unit = {}
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isAppUnlocked.collectAsStateWithLifecycle()

    val lockRequired = (prefs.biometricLockEnabled || prefs.pinLockEnabled) && !isUnlocked

    if (lockRequired) {
        AppLockScreen(
            biometricEnabled = prefs.biometricLockEnabled,
            pinEnabled = prefs.pinLockEnabled,
            onRequestBiometric = onRequestBiometric,
            onVerifyPin = { viewModel.verifyPin(it) }
        )
        return
    }

    if (!prefs.onboardingCompleted) {
        OnboardingScreen(
            prefs = prefs,
            onSelectTheme = { viewModel.setThemeMode(it) },
            onSelectAccent = { viewModel.setAccentColor(it) },
            onToggleBiometric = { viewModel.setBiometricLock(it) },
            onUpdateSyncPrefs = { interval, window -> viewModel.setSyncPreferences(interval, window) },
            onAddFirstAccount = { viewModel.setOnboardingCompleted(true) },
            onFinishSkip = { viewModel.setOnboardingCompleted(true) }
        )
        return
    }

    ApexMainShell(
        viewModel = viewModel,
        externalComposeRequest = externalComposeRequest,
        onConsumeExternalCompose = onConsumeExternalCompose
    )
}

@Composable
private fun ApexMainShell(
    viewModel: ApexMailViewModel,
    externalComposeRequest: Triple<String, String, String>?,
    onConsumeExternalCompose: () -> Unit
) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadMessageCount.collectAsStateWithLifecycle()
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    val outbox by viewModel.outbox.collectAsStateWithLifecycle()
    val scheduled by viewModel.scheduledEmails.collectAsStateWithLifecycle()
    val activeFilter by viewModel.activeFilter.collectAsStateWithLifecycle()
    val selectedAccountId by viewModel.selectedAccountId.collectAsStateWithLifecycle()

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(externalComposeRequest) {
        externalComposeRequest?.let { (to, subj, _) ->
            navController.navigate("compose?replyId=-1&mode=&draftId=-1&to=$to&subject=$subj")
            onConsumeExternalCompose()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ApexRoutes.MAIL
    val bottomTabs = listOf(
        Triple(ApexRoutes.MAIL, "Mail", Icons.Default.Mail),
        Triple(ApexRoutes.SEARCH, "Search", Icons.Default.Search),
        Triple(ApexRoutes.TASKS, "Tasks", Icons.Default.CheckBox),
        Triple(ApexRoutes.CALENDAR, "Calendar", Icons.Default.CalendarMonth),
        Triple(ApexRoutes.SETTINGS, "Settings", Icons.Default.Settings)
    )
    val isTopLevelRoute = bottomTabs.any { it.first == currentRoute }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = isTopLevelRoute,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(308.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    Text("Apex Mail", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))

                    // Account Switcher
                    if (accounts.isNotEmpty()) {
                        ApexSectionLabel("Accounts", Modifier.padding(horizontal = 12.dp))
                        accounts.forEach { acc ->
                            NavigationDrawerItem(
                                label = { Text(acc.nickname.ifBlank { acc.emailAddress }, maxLines = 1) },
                                icon = { AccountAvatar(acc.displayName, acc.colorHex, size = 28.dp) },
                                selected = selectedAccountId == acc.id,
                                onClick = {
                                    viewModel.selectAccount(acc.id)
                                    navController.navigate(ApexRoutes.MAIL) { launchSingleTop = true }
                                    scope.launch { drawerState.close() }
                                }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    }

                    ApexSectionLabel("Mailboxes", Modifier.padding(horizontal = 12.dp))
                    val drawerMailboxes = listOf(
                        Triple(MailboxFilter.UNIFIED_INBOX, Icons.Default.AllInbox, unreadCount),
                        Triple(MailboxFilter.PERSONAL, Icons.Default.Person, 0),
                        Triple(MailboxFilter.OFFICIAL, Icons.Default.Business, 0),
                        Triple(MailboxFilter.UNREAD, Icons.Default.MarkEmailUnread, unreadCount),
                        Triple(MailboxFilter.STARRED, Icons.Default.Star, 0),
                        Triple(MailboxFilter.IMPORTANT, Icons.Default.LabelImportant, 0),
                        Triple(MailboxFilter.SNOOZED, Icons.Default.Snooze, 0),
                        Triple(MailboxFilter.SENT, Icons.AutoMirrored.Filled.Send, 0),
                        Triple(MailboxFilter.DRAFTS, Icons.Default.Drafts, drafts.size),
                        Triple(MailboxFilter.ARCHIVE, Icons.Default.Archive, 0),
                        Triple(MailboxFilter.SPAM, Icons.Default.Report, 0),
                        Triple(MailboxFilter.TRASH, Icons.Default.Delete, 0)
                    )
                    drawerMailboxes.forEach { (filter, icon, count) ->
                        NavigationDrawerItem(
                            label = { Text(filter.label) },
                            icon = { Icon(icon, null) },
                            badge = if (count > 0) { { Badge { Text("$count") } } } else null,
                            selected = selectedAccountId == null && activeFilter == filter && currentRoute == ApexRoutes.MAIL,
                            onClick = {
                                viewModel.selectMailboxFilter(filter)
                                navController.navigate(ApexRoutes.MAIL) { launchSingleTop = true }
                                scope.launch { drawerState.close() }
                            }
                        )
                    }

                    NavigationDrawerItem(
                        label = { Text("Outbox") },
                        icon = { Icon(Icons.Default.Outbox, null) },
                        badge = if (outbox.isNotEmpty()) { { Badge { Text("${outbox.size}") } } } else null,
                        selected = currentRoute == ApexRoutes.OUTBOX,
                        onClick = { navController.navigate(ApexRoutes.OUTBOX); scope.launch { drawerState.close() } }
                    )
                    NavigationDrawerItem(
                        label = { Text("Scheduled") },
                        icon = { Icon(Icons.Default.ScheduleSend, null) },
                        badge = if (scheduled.isNotEmpty()) { { Badge { Text("${scheduled.size}") } } } else null,
                        selected = currentRoute == ApexRoutes.SCHEDULED,
                        onClick = { navController.navigate(ApexRoutes.SCHEDULED); scope.launch { drawerState.close() } }
                    )

                    val customFolders = folders.filter { !it.isHidden && it.specialUse == "CUSTOM" }
                    if (customFolders.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        ApexSectionLabel("Custom Folders", Modifier.padding(horizontal = 12.dp))
                        customFolders.forEach { f ->
                            NavigationDrawerItem(
                                label = { Text(f.displayName) },
                                icon = { Icon(Icons.Default.Folder, null) },
                                selected = false,
                                onClick = {
                                    viewModel.selectFolder(f.id)
                                    navController.navigate(ApexRoutes.MAIL) { launchSingleTop = true }
                                    scope.launch { drawerState.close() }
                                }
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    ApexSectionLabel("Workspace & Productivity", Modifier.padding(horizontal = 12.dp))
                    val tools = listOf(
                        Triple(ApexRoutes.FOLDERS, "Manage Folders", Icons.Default.Folder),
                        Triple(ApexRoutes.ATTACHMENTS, "Attachments", Icons.Default.AttachFile),
                        Triple(ApexRoutes.CONTACTS, "Contacts & Groups", Icons.Default.Contacts),
                        Triple(ApexRoutes.TEMPLATES, "Email Templates", Icons.Default.Description),
                        Triple(ApexRoutes.SIGNATURES, "Signatures", Icons.Default.Draw),
                        Triple(ApexRoutes.RULES, "Rules & Filters", Icons.Default.AutoFixHigh),
                        Triple(ApexRoutes.FOLLOWUP, "Follow-Up Tracker", Icons.Default.Schedule),
                        Triple(ApexRoutes.ANALYTICS, "Email Analytics", Icons.Default.Analytics),
                        Triple(ApexRoutes.ACCOUNTS, "Manage Accounts", Icons.Default.AccountCircle)
                    )
                    tools.forEach { (route, label, icon) ->
                        NavigationDrawerItem(
                            label = { Text(label) },
                            icon = { Icon(icon, null) },
                            selected = currentRoute == route,
                            onClick = {
                                navController.navigate(route)
                                scope.launch { drawerState.close() }
                            }
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (isTopLevelRoute && !useRail) {
                        NavigationBar {
                            bottomTabs.forEach { (route, label, icon) ->
                                NavigationBarItem(
                                    selected = currentRoute == route,
                                    onClick = {
                                        navController.navigate(route) {
                                            popUpTo(ApexRoutes.MAIL) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    modifier = Modifier.testTag("nav_tab_$route")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    if (isTopLevelRoute && useRail) {
                        NavigationRail {
                            Spacer(Modifier.height(16.dp))
                            bottomTabs.forEach { (route, label, icon) ->
                                NavigationRailItem(
                                    selected = currentRoute == route,
                                    onClick = {
                                        navController.navigate(route) {
                                            popUpTo(ApexRoutes.MAIL) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ApexRoutes.MAIL,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable(ApexRoutes.MAIL) {
                            UnifiedInboxScreen(
                                viewModel = viewModel,
                                onOpenDrawer = { scope.launch { drawerState.open() } },
                                onOpenMessage = { id -> navController.navigate("detail/$id") },
                                onCompose = { navController.navigate("compose?replyId=-1&mode=&draftId=-1&to=&subject=") },
                                onAddAccount = { navController.navigate(ApexRoutes.PROVIDERS) },
                                onOpenDraft = { dId -> navController.navigate("compose?replyId=-1&mode=&draftId=$dId&to=&subject=") },
                                onOpenOutbox = { navController.navigate(ApexRoutes.OUTBOX) },
                                onOpenScheduled = { navController.navigate(ApexRoutes.SCHEDULED) }
                            )
                        }
                        composable(ApexRoutes.SEARCH) {
                            AdvancedSearchScreen(viewModel = viewModel, onOpenMessage = { id -> navController.navigate("detail/$id") })
                        }
                        composable(ApexRoutes.TASKS) { TasksScreen(viewModel) }
                        composable(ApexRoutes.CALENDAR) { CalendarRemindersScreen(viewModel) }
                        composable(ApexRoutes.SETTINGS) { SettingsHubScreen(onNavigate = { route -> navController.navigate(route) }) }
                        composable(ApexRoutes.PROVIDERS) {
                            ProviderSelectionScreen(
                                onBack = { navController.popBackStack() },
                                onSelectProvider = { pId -> navController.navigate("config_account/$pId") }
                            )
                        }
                        composable(
                            ApexRoutes.CONFIG_ACCOUNT,
                            arguments = listOf(navArgument("providerId") { type = NavType.StringType })
                        ) { entry ->
                            val pId = entry.arguments?.getString("providerId") ?: "custom_imap"
                            AccountConfigurationScreen(
                                providerId = pId,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onSaved = {
                                    navController.navigate(ApexRoutes.MAIL) {
                                        popUpTo(ApexRoutes.MAIL) { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable(ApexRoutes.ACCOUNTS) {
                            AccountManagementScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onAddAccount = { navController.navigate(ApexRoutes.PROVIDERS) }
                            )
                        }
                        composable(
                            ApexRoutes.DETAIL,
                            arguments = listOf(navArgument("messageId") { type = NavType.LongType })
                        ) { entry ->
                            val mId = entry.arguments?.getLong("messageId") ?: -1L
                            EmailDetailScreen(
                                messageId = mId,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onReply = { id, mode -> navController.navigate("compose?replyId=$id&mode=$mode&draftId=-1&to=&subject=") }
                            )
                        }
                        composable(
                            ApexRoutes.COMPOSE,
                            arguments = listOf(
                                navArgument("replyId") { type = NavType.LongType; defaultValue = -1L },
                                navArgument("mode") { type = NavType.StringType; defaultValue = "" },
                                navArgument("draftId") { type = NavType.LongType; defaultValue = -1L },
                                navArgument("to") { type = NavType.StringType; defaultValue = "" },
                                navArgument("subject") { type = NavType.StringType; defaultValue = "" }
                            )
                        ) { entry ->
                            val rId = entry.arguments?.getLong("replyId")?.takeIf { it > 0 }
                            val mode = entry.arguments?.getString("mode")?.takeIf { it.isNotBlank() }
                            val dId = entry.arguments?.getLong("draftId")?.takeIf { it > 0 }
                            val to = entry.arguments?.getString("to").orEmpty()
                            val subj = entry.arguments?.getString("subject").orEmpty()
                            ComposeEmailScreen(
                                viewModel = viewModel,
                                replyMessageId = rId,
                                replyMode = mode,
                                draftId = dId,
                                initialTo = to,
                                initialSubject = subj,
                                onClose = { navController.popBackStack() }
                            )
                        }
                        composable(ApexRoutes.OUTBOX) { OutboxScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SCHEDULED) { ScheduledEmailsScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.FOLDERS) {
                            FolderManagerScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onOpenFolder = { fId ->
                                    viewModel.selectFolder(fId)
                                    navController.navigate(ApexRoutes.MAIL) { launchSingleTop = true }
                                }
                            )
                        }
                        composable(ApexRoutes.ATTACHMENTS) { AttachmentManagerScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.CONTACTS) {
                            ContactsScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onComposeTo = { email -> navController.navigate("compose?replyId=-1&mode=&draftId=-1&to=$email&subject=") }
                            )
                        }
                        composable(ApexRoutes.TEMPLATES) { TemplatesScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SIGNATURES) { SignaturesScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.RULES) { RulesScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.FOLLOWUP) {
                            FollowUpTrackerScreen(
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() },
                                onComposeFollowUp = { email, subj -> navController.navigate("compose?replyId=-1&mode=&draftId=-1&to=$email&subject=$subj") }
                            )
                        }
                        composable(ApexRoutes.ANALYTICS) { AnalyticsDashboardScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SETTINGS_GENERAL) { GeneralSettingsScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SETTINGS_SYNC) { SyncSettingsScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SETTINGS_NOTIFICATIONS) { NotificationSettingsScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SETTINGS_SECURITY) { SecuritySettingsScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SETTINGS_STORAGE) { StorageManagementScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SETTINGS_BACKUP) { BackupRestoreScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SETTINGS_DIAGNOSTICS) { DiagnosticsScreen(viewModel, onBack = { navController.popBackStack() }) }
                        composable(ApexRoutes.SETTINGS_HELP) { HelpAboutScreen(onBack = { navController.popBackStack() }) }
                    }
                }
            }
        }
    }
}
