package com.tendaf6.manager.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tenda_prefs")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

enum class GuardMode(val label: String) {
    OFF("Off"),
    SAFE_15M("Safe (Every 15 min)"),
    ACTIVE_60S("Active Guard (Every 60s)"),
}

enum class RefreshInterval(val label: String, val millis: Long) {
    FAST_2S("Fast (2s)", 2000L),
    BALANCED_3S("Balanced (3s)", 3000L),
    SAFE_5S("Safe (5s)", 5000L),
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val guardMode: GuardMode = GuardMode.SAFE_15M,
    val refreshInterval: RefreshInterval = RefreshInterval.SAFE_5S,
    val unknownDeviceAlerts: Boolean = true,
    val autoLogoutOnBackground: Boolean = false,
    val fairDownLimitKbps: Int = 256,
    val fairUpLimitKbps: Int = 128,
    val lastFirmwareVersion: String = "",
    val autoSnapshotBeforeRisky: Boolean = true,
    val lastWanIp: String = "",
    val lastWanConnectTimeSec: Long = 0L,
)

class AppPreferences(private val context: Context) {

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[KEY_THEME]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            guardMode = prefs[KEY_GUARD_MODE]
                ?.let { runCatching { GuardMode.valueOf(it) }.getOrNull() }
                ?: GuardMode.SAFE_15M,
            refreshInterval = prefs[KEY_REFRESH_INTERVAL]
                ?.let { runCatching { RefreshInterval.valueOf(it) }.getOrNull() }
                ?: RefreshInterval.SAFE_5S,
            unknownDeviceAlerts = prefs[KEY_UNKNOWN_ALERTS] ?: true,
            autoLogoutOnBackground = prefs[KEY_AUTO_LOGOUT] ?: false,
            fairDownLimitKbps = prefs[KEY_FAIR_DOWN] ?: 256,
            fairUpLimitKbps = prefs[KEY_FAIR_UP] ?: 128,
            lastFirmwareVersion = prefs[KEY_FIRMWARE].orEmpty(),
            autoSnapshotBeforeRisky = prefs[KEY_AUTO_SNAPSHOT] ?: true,
            lastWanIp = prefs[KEY_LAST_WAN_IP].orEmpty(),
            lastWanConnectTimeSec = prefs[KEY_LAST_WAN_UPTIME]?.toLong() ?: 0L,
        )
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[KEY_THEME] = mode.name }
    }

    suspend fun setGuardMode(mode: GuardMode) {
        context.dataStore.edit { it[KEY_GUARD_MODE] = mode.name }
    }

    suspend fun setRefreshInterval(interval: RefreshInterval) {
        context.dataStore.edit { it[KEY_REFRESH_INTERVAL] = interval.name }
    }

    suspend fun setUnknownDeviceAlerts(enabled: Boolean) {
        context.dataStore.edit { it[KEY_UNKNOWN_ALERTS] = enabled }
    }

    suspend fun setAutoLogoutOnBackground(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_LOGOUT] = enabled }
    }

    suspend fun setFairModeLimits(downKbps: Int, upKbps: Int) {
        context.dataStore.edit {
            it[KEY_FAIR_DOWN] = downKbps.coerceIn(1, 38400)
            it[KEY_FAIR_UP] = upKbps.coerceIn(1, 38400)
        }
    }

    suspend fun setLastFirmwareVersion(version: String) {
        context.dataStore.edit { it[KEY_FIRMWARE] = version }
    }

    suspend fun setAutoSnapshotBeforeRisky(enabled: Boolean) {
        context.dataStore.edit { it[KEY_AUTO_SNAPSHOT] = enabled }
    }

    suspend fun setLastWanState(ip: String, uptimeSec: Long) {
        context.dataStore.edit {
            it[KEY_LAST_WAN_IP] = ip
            it[KEY_LAST_WAN_UPTIME] = uptimeSec.toInt().coerceAtLeast(0)
        }
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_GUARD_MODE = stringPreferencesKey("guard_mode")
        private val KEY_REFRESH_INTERVAL = stringPreferencesKey("refresh_interval")
        private val KEY_UNKNOWN_ALERTS = booleanPreferencesKey("unknown_alerts")
        private val KEY_AUTO_LOGOUT = booleanPreferencesKey("auto_logout")
        private val KEY_FAIR_DOWN = intPreferencesKey("fair_down_kbps")
        private val KEY_FAIR_UP = intPreferencesKey("fair_up_kbps")
        private val KEY_FIRMWARE = stringPreferencesKey("last_firmware")
        private val KEY_AUTO_SNAPSHOT = booleanPreferencesKey("auto_snapshot_risky")
        private val KEY_LAST_WAN_IP = stringPreferencesKey("last_wan_ip")
        private val KEY_LAST_WAN_UPTIME = intPreferencesKey("last_wan_uptime")
    }
}
