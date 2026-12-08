package com.example.apexmail.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.apexmail.core.common.InboxDensity
import com.example.apexmail.core.common.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.apexDataStore: DataStore<Preferences> by preferencesDataStore(name = "apex_mail_prefs")

data class ApexUserPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val accentColorHex: Long = 0xFF2563EB,
    val inboxDensity: InboxDensity = InboxDensity.COMFORTABLE,
    val fontScale: Float = 1.0f,
    val blockRemoteImages: Boolean = true,
    val undoSendSeconds: Int = 5,
    val biometricLockEnabled: Boolean = false,
    val pinLockEnabled: Boolean = false,
    val autoLockMinutes: Int = 5,
    val screenshotProtection: Boolean = false,
    val hideNotificationPreviews: Boolean = false,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartHour: Int = 22,
    val quietHoursEndHour: Int = 7,
    val disablePromotionalNotifications: Boolean = true,
    val wifiOnlyAttachments: Boolean = true,
    val maxAutoDownloadKb: Int = 2048,
    val maxCacheSizeMb: Int = 512,
    val autoCleanupDays: Int = 60,
    val defaultSyncIntervalMinutes: Int = 15,
    val defaultSyncWindowDays: Int = 30,
    val swipeLeftAction: String = "DELETE",
    val swipeRightAction: String = "ARCHIVE",
    val androidContactsSyncEnabled: Boolean = false
)

class ApexPreferencesRepository(private val context: Context) {

    val preferences: Flow<ApexUserPreferences> = context.apexDataStore.data.map { p ->
        ApexUserPreferences(
            onboardingCompleted = p[KEY_ONBOARDING] ?: false,
            themeMode = runCatching { ThemeMode.valueOf(p[KEY_THEME] ?: ThemeMode.DARK.name) }
                .getOrDefault(ThemeMode.DARK),
            dynamicColor = p[KEY_DYNAMIC_COLOR] ?: false,
            accentColorHex = p[KEY_ACCENT_COLOR]?.toLongOrNull() ?: 0xFF2563EB,
            inboxDensity = runCatching { InboxDensity.valueOf(p[KEY_DENSITY] ?: InboxDensity.COMFORTABLE.name) }
                .getOrDefault(InboxDensity.COMFORTABLE),
            fontScale = p[KEY_FONT_SCALE] ?: 1.0f,
            blockRemoteImages = p[KEY_BLOCK_IMAGES] ?: true,
            undoSendSeconds = p[KEY_UNDO_SEND_SEC] ?: 5,
            biometricLockEnabled = p[KEY_BIOMETRIC_LOCK] ?: false,
            pinLockEnabled = p[KEY_PIN_LOCK] ?: false,
            autoLockMinutes = p[KEY_AUTO_LOCK_MIN] ?: 5,
            screenshotProtection = p[KEY_SCREENSHOT_PROTECT] ?: false,
            hideNotificationPreviews = p[KEY_HIDE_NOTIF_PREVIEW] ?: false,
            quietHoursEnabled = p[KEY_QUIET_HOURS] ?: false,
            quietHoursStartHour = p[KEY_QUIET_START] ?: 22,
            quietHoursEndHour = p[KEY_QUIET_END] ?: 7,
            disablePromotionalNotifications = p[KEY_DISABLE_PROMO_NOTIF] ?: true,
            wifiOnlyAttachments = p[KEY_WIFI_ONLY_ATTACH] ?: true,
            maxAutoDownloadKb = p[KEY_MAX_AUTODOWNLOAD_KB] ?: 2048,
            maxCacheSizeMb = p[KEY_MAX_CACHE_MB] ?: 512,
            autoCleanupDays = p[KEY_AUTO_CLEANUP_DAYS] ?: 60,
            defaultSyncIntervalMinutes = p[KEY_SYNC_INTERVAL_MIN] ?: 15,
            defaultSyncWindowDays = p[KEY_SYNC_WINDOW_DAYS] ?: 30,
            swipeLeftAction = p[KEY_SWIPE_LEFT] ?: "DELETE",
            swipeRightAction = p[KEY_SWIPE_RIGHT] ?: "ARCHIVE",
            androidContactsSyncEnabled = p[KEY_CONTACTS_SYNC] ?: false
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) = edit { it[KEY_ONBOARDING] = completed }
    suspend fun setThemeMode(mode: ThemeMode) = edit { it[KEY_THEME] = mode.name }
    suspend fun setDynamicColor(enabled: Boolean) = edit { it[KEY_DYNAMIC_COLOR] = enabled }
    suspend fun setAccentColor(colorHex: Long) = edit { it[KEY_ACCENT_COLOR] = colorHex.toString() }
    suspend fun setInboxDensity(density: InboxDensity) = edit { it[KEY_DENSITY] = density.name }
    suspend fun setFontScale(scale: Float) = edit { it[KEY_FONT_SCALE] = scale.coerceIn(0.85f, 1.35f) }
    suspend fun setBlockRemoteImages(block: Boolean) = edit { it[KEY_BLOCK_IMAGES] = block }
    suspend fun setUndoSendSeconds(seconds: Int) = edit { it[KEY_UNDO_SEND_SEC] = seconds.coerceIn(0, 30) }
    suspend fun setBiometricLockEnabled(enabled: Boolean) = edit { it[KEY_BIOMETRIC_LOCK] = enabled }
    suspend fun setPinLockEnabled(enabled: Boolean) = edit { it[KEY_PIN_LOCK] = enabled }
    suspend fun setAutoLockMinutes(minutes: Int) = edit { it[KEY_AUTO_LOCK_MIN] = minutes }
    suspend fun setScreenshotProtection(enabled: Boolean) = edit { it[KEY_SCREENSHOT_PROTECT] = enabled }
    suspend fun setHideNotificationPreviews(enabled: Boolean) = edit { it[KEY_HIDE_NOTIF_PREVIEW] = enabled }
    suspend fun setQuietHours(enabled: Boolean, startHour: Int, endHour: Int) = edit {
        it[KEY_QUIET_HOURS] = enabled
        it[KEY_QUIET_START] = startHour
        it[KEY_QUIET_END] = endHour
    }
    suspend fun setDisablePromotionalNotifications(disabled: Boolean) = edit { it[KEY_DISABLE_PROMO_NOTIF] = disabled }
    suspend fun setWifiOnlyAttachments(wifiOnly: Boolean) = edit { it[KEY_WIFI_ONLY_ATTACH] = wifiOnly }
    suspend fun setMaxAutoDownloadKb(kb: Int) = edit { it[KEY_MAX_AUTODOWNLOAD_KB] = kb }
    suspend fun setMaxCacheSizeMb(mb: Int) = edit { it[KEY_MAX_CACHE_MB] = mb }
    suspend fun setAutoCleanupDays(days: Int) = edit { it[KEY_AUTO_CLEANUP_DAYS] = days }
    suspend fun setDefaultSyncIntervalMinutes(minutes: Int) = edit { it[KEY_SYNC_INTERVAL_MIN] = minutes }
    suspend fun setDefaultSyncWindowDays(days: Int) = edit { it[KEY_SYNC_WINDOW_DAYS] = days }
    suspend fun setSwipeActions(left: String, right: String) = edit {
        it[KEY_SWIPE_LEFT] = left
        it[KEY_SWIPE_RIGHT] = right
    }
    suspend fun setAndroidContactsSyncEnabled(enabled: Boolean) = edit { it[KEY_CONTACTS_SYNC] = enabled }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.apexDataStore.edit(block)
    }

    companion object {
        private val KEY_ONBOARDING = booleanPreferencesKey("onboarding_completed")
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_ACCENT_COLOR = stringPreferencesKey("accent_color")
        private val KEY_DENSITY = stringPreferencesKey("inbox_density")
        private val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        private val KEY_BLOCK_IMAGES = booleanPreferencesKey("block_remote_images")
        private val KEY_UNDO_SEND_SEC = intPreferencesKey("undo_send_seconds")
        private val KEY_BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        private val KEY_PIN_LOCK = booleanPreferencesKey("pin_lock")
        private val KEY_AUTO_LOCK_MIN = intPreferencesKey("auto_lock_minutes")
        private val KEY_SCREENSHOT_PROTECT = booleanPreferencesKey("screenshot_protection")
        private val KEY_HIDE_NOTIF_PREVIEW = booleanPreferencesKey("hide_notif_previews")
        private val KEY_QUIET_HOURS = booleanPreferencesKey("quiet_hours")
        private val KEY_QUIET_START = intPreferencesKey("quiet_start")
        private val KEY_QUIET_END = intPreferencesKey("quiet_end")
        private val KEY_DISABLE_PROMO_NOTIF = booleanPreferencesKey("disable_promo_notif")
        private val KEY_WIFI_ONLY_ATTACH = booleanPreferencesKey("wifi_only_attachments")
        private val KEY_MAX_AUTODOWNLOAD_KB = intPreferencesKey("max_autodownload_kb")
        private val KEY_MAX_CACHE_MB = intPreferencesKey("max_cache_mb")
        private val KEY_AUTO_CLEANUP_DAYS = intPreferencesKey("auto_cleanup_days")
        private val KEY_SYNC_INTERVAL_MIN = intPreferencesKey("sync_interval_min")
        private val KEY_SYNC_WINDOW_DAYS = intPreferencesKey("sync_window_days")
        private val KEY_SWIPE_LEFT = stringPreferencesKey("swipe_left")
        private val KEY_SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        private val KEY_CONTACTS_SYNC = booleanPreferencesKey("android_contacts_sync")
    }
}
