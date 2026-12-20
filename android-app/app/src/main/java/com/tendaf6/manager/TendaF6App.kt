package com.tendaf6.manager

import android.app.Application
import com.tendaf6.manager.automation.NotificationHelper
import com.tendaf6.manager.automation.UnknownDeviceWorker
import com.tendaf6.manager.core.router.RouterRepository
import com.tendaf6.manager.core.router.TendaApiClient
import com.tendaf6.manager.core.router.WifiNetworkGuard
import com.tendaf6.manager.data.AppDatabase
import com.tendaf6.manager.data.AppPreferences
import com.tendaf6.manager.data.GuardMode
import com.tendaf6.manager.data.SecureCredentialStore
import com.tendaf6.manager.engine.ConfigSnapshotManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TendaF6App : Application() {

    lateinit var database: AppDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var credentialStore: SecureCredentialStore
        private set
    lateinit var apiClient: TendaApiClient
        private set
    lateinit var wifiGuard: WifiNetworkGuard
        private set
    lateinit var repository: RouterRepository
        private set
    lateinit var snapshotManager: ConfigSnapshotManager
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        database = AppDatabase.getInstance(this)
        preferences = AppPreferences(this)
        credentialStore = SecureCredentialStore(this)
        apiClient = TendaApiClient()
        wifiGuard = WifiNetworkGuard(this)
        wifiGuard.startMonitoring()
        repository = RouterRepository(
            api = apiClient,
            credentialStore = credentialStore,
            db = database,
            prefs = preferences,
            wifiGuard = wifiGuard,
        )
        snapshotManager = ConfigSnapshotManager(this, apiClient, database)

        appScope.launch {
            val settings = preferences.getSettings()
            if (repository.isConfigured() && settings.unknownDeviceAlerts && settings.guardMode == GuardMode.SAFE_15M) {
                UnknownDeviceWorker.schedule(this@TendaF6App)
            }
        }
    }
}
