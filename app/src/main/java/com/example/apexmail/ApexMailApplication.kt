package com.example.apexmail

import android.app.Application
import android.content.Context
import com.example.apexmail.core.backup.BackupRestoreManager
import com.example.apexmail.core.database.ApexDatabase
import com.example.apexmail.core.datastore.ApexPreferencesRepository
import com.example.apexmail.core.email.ProviderRouter
import com.example.apexmail.core.notifications.ApexNotificationManager
import com.example.apexmail.core.security.AppLockManager
import com.example.apexmail.core.security.KeystoreVault
import com.example.apexmail.core.security.OAuthPkceManager
import com.example.apexmail.core.sync.ApexWorkScheduler
import com.example.apexmail.core.sync.SyncEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Clean Constructor-Injected Dependency Graph for Apex Mail.
 */
class ApexAppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: ApexDatabase = ApexDatabase.create(appContext)
    val preferencesRepository: ApexPreferencesRepository = ApexPreferencesRepository(appContext)
    val keystoreVault: KeystoreVault = KeystoreVault(appContext)
    val appLockManager: AppLockManager = AppLockManager(keystoreVault)
    val oauthPkceManager: OAuthPkceManager = OAuthPkceManager()
    val providerRouter: ProviderRouter = ProviderRouter()
    val notificationManager: ApexNotificationManager = ApexNotificationManager(appContext)
    val workScheduler: ApexWorkScheduler = ApexWorkScheduler(appContext)
    val backupRestoreManager: BackupRestoreManager = BackupRestoreManager(database)
    val syncEngine: SyncEngine = SyncEngine(
        context = appContext,
        database = database,
        vault = keystoreVault,
        oauthPkceManager = oauthPkceManager,
        providerRouter = providerRouter,
        preferencesRepository = preferencesRepository,
        notificationManager = notificationManager
    )
}

class ApexMailApplication : Application() {
    lateinit var container: ApexAppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = ApexAppContainer(this)
        container.notificationManager.ensureChannels()
        appScope.launch {
            ApexDatabase.seedDefaultTemplates(container.database.productivityDao())
        }
    }
}
