// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.data

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.tandem.core.identity.IdentityBackend
import app.tandem.protocol.DeviceNameFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "tandem_settings")

/** Preferences DataStore: our deviceId, identity backend, custom IPs and onboarding state. */
@Singleton
class SettingsStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val store: DataStore<Preferences> get() = context.settingsDataStore

        private val deviceIdKey = stringPreferencesKey("device_id")
        private val backendKey = stringPreferencesKey("identity_backend")
        private val customIpsKey = stringSetPreferencesKey("custom_ips")
        private val onboardingKey = booleanPreferencesKey("onboarding_done")
        private val clipboardHistoryKey = booleanPreferencesKey("clipboard_history")
        private val skipSensitiveKey = booleanPreferencesKey("clipboard_skip_sensitive")
        private val notifShowKey = booleanPreferencesKey("notif_show_on_laptop")
        private val notifScreenOffKey = booleanPreferencesKey("notif_screen_off_only")
        private val callAlertsKey = booleanPreferencesKey("call_alerts")
        private val pauseMediaKey = booleanPreferencesKey("call_pause_media")
        private val smsFromLaptopKey = booleanPreferencesKey("sms_from_laptop")
        private val sftpEnabledKey = booleanPreferencesKey("sftp_enabled")
        private val sftpFoldersKey = stringSetPreferencesKey("sftp_folders")
        private val notifQuietEnabledKey = booleanPreferencesKey("notif_quiet_enabled")
        private val notifQuietStartKey = intPreferencesKey("notif_quiet_start")
        private val notifQuietEndKey = intPreferencesKey("notif_quiet_end")
        private val notifBundleKey = booleanPreferencesKey("notif_bundle_bursts")
        private val pinnedCommandsKey = stringSetPreferencesKey("pinned_commands")
        private val activityLogKey = booleanPreferencesKey("activity_log")
        private val syncPolicyEnabledKey = booleanPreferencesKey("sync_policy_enabled")
        private val syncBatteryThresholdKey = intPreferencesKey("sync_battery_threshold")
        private val syncPauseOnSaverKey = booleanPreferencesKey("sync_pause_on_saver")
        private val syncPauseOnMeteredKey = booleanPreferencesKey("sync_pause_on_metered")
        private val batterySaverModeKey = booleanPreferencesKey("battery_saver_mode")
        private val laptopAlertEnabledKey = booleanPreferencesKey("laptop_alert_enabled")
        private val laptopAlertThresholdKey = intPreferencesKey("laptop_alert_threshold")
        private val autoSendEnabledKey = booleanPreferencesKey("autosend_enabled")
        private val autoSendFoldersKey = stringSetPreferencesKey("autosend_folders")
        private val autoSendAutomaticKey = booleanPreferencesKey("autosend_automatic")
        private val autoSendSsidKey = stringPreferencesKey("autosend_ssid")
        private val autoSendChargingKey = booleanPreferencesKey("autosend_charging")
        private val autoSendDeviceKey = stringPreferencesKey("autosend_device")
        private val autoSendSinceKey = longPreferencesKey("autosend_since_sec")
        private val otpEnabledKey = booleanPreferencesKey("otp_enabled")
        private val otpSmsKey = booleanPreferencesKey("otp_sms")
        private val otpAppsKey = stringSetPreferencesKey("otp_apps")
        private val otpTargetsKey = stringSetPreferencesKey("otp_targets")
        private val otpAutoClearKey = booleanPreferencesKey("otp_auto_clear")

        /** 32 hex characters with no dashes, matching the desktop's deviceId pattern. Generated once. */
        suspend fun ensureDeviceId(): String {
            store.data.first()[deviceIdKey]?.let { return it }
            val fresh = UUID.randomUUID().toString().replace("-", "")
            store.edit { it[deviceIdKey] = fresh }
            return fresh
        }

        suspend fun identityBackend(): IdentityBackend? =
            store.data.first()[backendKey]?.let { name -> IdentityBackend.entries.firstOrNull { it.name == name } }

        suspend fun setIdentityBackend(backend: IdentityBackend) {
            store.edit { it[backendKey] = backend.name }
        }

        val customIps: Flow<Set<String>> get() = store.data.map { it[customIpsKey] ?: emptySet() }

        suspend fun addCustomIp(ip: String) {
            store.edit { it[customIpsKey] = (it[customIpsKey] ?: emptySet()) + ip }
        }

        suspend fun removeCustomIp(ip: String) {
            store.edit { it[customIpsKey] = (it[customIpsKey] ?: emptySet()) - ip }
        }

        val onboardingDone: Flow<Boolean> get() = store.data.map { it[onboardingKey] ?: false }

        suspend fun setOnboardingDone() {
            store.edit { it[onboardingKey] = true }
        }

        /** Keep a local history of clipboard text. Off by default. */
        val clipboardHistory: Flow<Boolean> get() = store.data.map { it[clipboardHistoryKey] ?: false }

        suspend fun setClipboardHistory(enabled: Boolean) {
            store.edit { it[clipboardHistoryKey] = enabled }
        }

        /** Skip clipboard text the system marks as sensitive (API 33+). On by default. */
        val skipSensitiveClips: Flow<Boolean> get() = store.data.map { it[skipSensitiveKey] ?: true }

        /** Send phone notifications to the laptop. On by default. */
        val notifShowOnLaptop: Flow<Boolean> get() = store.data.map { it[notifShowKey] ?: true }

        suspend fun setNotifShowOnLaptop(enabled: Boolean) {
            store.edit { it[notifShowKey] = enabled }
        }

        /** Send notifications only while the phone screen is off. Off by default. */
        val notifScreenOffOnly: Flow<Boolean> get() = store.data.map { it[notifScreenOffKey] ?: false }

        suspend fun setNotifScreenOffOnly(enabled: Boolean) {
            store.edit { it[notifScreenOffKey] = enabled }
        }

        /** Do not send notifications between [notifQuietStart] and [notifQuietEnd]. Off by default. */
        val notifQuietEnabled: Flow<Boolean> get() = store.data.map { it[notifQuietEnabledKey] ?: false }

        suspend fun setNotifQuietEnabled(enabled: Boolean) {
            store.edit { it[notifQuietEnabledKey] = enabled }
        }

        /** Start of quiet hours, in minutes after midnight. 22:00 by default. */
        val notifQuietStart: Flow<Int> get() = store.data.map { it[notifQuietStartKey] ?: DEFAULT_QUIET_START }

        /** End of quiet hours, in minutes after midnight. 07:00 by default. */
        val notifQuietEnd: Flow<Int> get() = store.data.map { it[notifQuietEndKey] ?: DEFAULT_QUIET_END }

        suspend fun setNotifQuietHours(
            startMinute: Int,
            endMinute: Int,
        ) {
            store.edit {
                it[notifQuietStartKey] = startMinute
                it[notifQuietEndKey] = endMinute
            }
        }

        /** Replace a burst of notifications from one app with a single summary. Off by default. */
        val notifBundleBursts: Flow<Boolean> get() = store.data.map { it[notifBundleKey] ?: false }

        suspend fun setNotifBundleBursts(enabled: Boolean) {
            store.edit { it[notifBundleKey] = enabled }
        }

        /** Tell the laptop about incoming calls. On by default. */
        val callAlerts: Flow<Boolean> get() = store.data.map { it[callAlertsKey] ?: true }

        suspend fun setCallAlerts(enabled: Boolean) {
            store.edit { it[callAlertsKey] = enabled }
        }

        /** Pause the laptop's media player when a call rings. On by default. */
        val pauseMediaOnCall: Flow<Boolean> get() = store.data.map { it[pauseMediaKey] ?: true }

        suspend fun setPauseMediaOnCall(enabled: Boolean) {
            store.edit { it[pauseMediaKey] = enabled }
        }

        /** Read and send texts from the laptop. On by default, but nothing works until SMS access is granted. */
        val smsFromLaptop: Flow<Boolean> get() = store.data.map { it[smsFromLaptopKey] ?: true }

        suspend fun setSmsFromLaptop(enabled: Boolean) {
            store.edit { it[smsFromLaptopKey] = enabled }
        }

        /** Let the laptop browse the phone's files. Off by default: it opens the storage to the network. */
        val sftpEnabled: Flow<Boolean> get() = store.data.map { it[sftpEnabledKey] ?: false }

        suspend fun setSftpEnabled(enabled: Boolean) {
            store.edit { it[sftpEnabledKey] = enabled }
        }

        /** Top-level storage folders the laptop may reach. */
        val sftpFolders: Flow<Set<String>> get() = store.data.map { it[sftpFoldersKey] ?: DEFAULT_SFTP_FOLDERS }

        suspend fun setSftpFolders(folders: Set<String>) {
            store.edit { it[sftpFoldersKey] = folders }
        }

        /** Keys of run commands pinned as status cards. They run each time the commands screen opens. */
        val pinnedCommands: Flow<Set<String>> get() = store.data.map { it[pinnedCommandsKey] ?: emptySet() }

        suspend fun setCommandPinned(
            key: String,
            pinned: Boolean,
        ) {
            store.edit { prefs ->
                val current = prefs[pinnedCommandsKey] ?: emptySet()
                prefs[pinnedCommandsKey] = if (pinned) current + key else current - key
            }
        }

        /** Keep a local log of what each laptop did: packet types and times, never contents. On by default. */
        val activityLogEnabled: Flow<Boolean> get() = store.data.map { it[activityLogKey] ?: true }

        suspend fun setActivityLogEnabled(enabled: Boolean) {
            store.edit { it[activityLogKey] = enabled }
        }

        /** Pause background sync on low battery, in Battery Saver or on a metered network. Off by default. */
        val syncPolicyEnabled: Flow<Boolean> get() = store.data.map { it[syncPolicyEnabledKey] ?: false }

        suspend fun setSyncPolicyEnabled(enabled: Boolean) {
            store.edit { it[syncPolicyEnabledKey] = enabled }
        }

        /** Pause below this battery percent when not charging. 15 by default; zero turns the rule off. */
        val syncBatteryThreshold: Flow<Int> get() = store.data.map { it[syncBatteryThresholdKey] ?: 15 }

        suspend fun setSyncBatteryThreshold(percent: Int) {
            store.edit { it[syncBatteryThresholdKey] = percent }
        }

        /** Pause while Battery Saver is on. On by default, once the policy itself is on. */
        val syncPauseOnBatterySaver: Flow<Boolean> get() = store.data.map { it[syncPauseOnSaverKey] ?: true }

        suspend fun setSyncPauseOnBatterySaver(enabled: Boolean) {
            store.edit { it[syncPauseOnSaverKey] = enabled }
        }

        /** Pause on a metered network. Off by default. */
        val syncPauseOnMetered: Flow<Boolean> get() = store.data.map { it[syncPauseOnMeteredKey] ?: false }

        suspend fun setSyncPauseOnMetered(enabled: Boolean) {
            store.edit { it[syncPauseOnMeteredKey] = enabled }
        }

        /** Manual battery saver: stops background sync until the user turns it off. Off by default. */
        val batterySaverMode: Flow<Boolean> get() = store.data.map { it[batterySaverModeKey] ?: false }

        suspend fun setBatterySaverMode(enabled: Boolean) {
            store.edit { it[batterySaverModeKey] = enabled }
        }

        /** Warn when the laptop's battery runs low. Off by default. */
        val laptopAlertEnabled: Flow<Boolean> get() = store.data.map { it[laptopAlertEnabledKey] ?: false }

        suspend fun setLaptopAlertEnabled(enabled: Boolean) {
            store.edit { it[laptopAlertEnabledKey] = enabled }
        }

        /** Warn below this laptop battery percent. 15 by default. */
        val laptopAlertThreshold: Flow<Int> get() = store.data.map { it[laptopAlertThresholdKey] ?: 15 }

        suspend fun setLaptopAlertThreshold(percent: Int) {
            store.edit { it[laptopAlertThresholdKey] = percent }
        }

        /** Offer or send new pictures to the laptop. Off by default. */
        val autoSendEnabled: Flow<Boolean> get() = store.data.map { it[autoSendEnabledKey] ?: false }

        /** Which picture folders count: names of the auto-send folders, such as CAMERA and SCREENSHOTS. */
        val autoSendFolders: Flow<Set<String>> get() = store.data.map { it[autoSendFoldersKey] ?: emptySet() }

        /** True to send at once, false (the default) to ask with a notification first. */
        val autoSendAutomatic: Flow<Boolean> get() = store.data.map { it[autoSendAutomaticKey] ?: false }

        /** Send only on this Wi-Fi, or null for any network. */
        val autoSendSsid: Flow<String?> get() = store.data.map { it[autoSendSsidKey] }

        val autoSendOnlyWhileCharging: Flow<Boolean> get() = store.data.map { it[autoSendChargingKey] ?: false }

        /** The laptop to send to, or null for the first connected one. */
        val autoSendDevice: Flow<String?> get() = store.data.map { it[autoSendDeviceKey] }

        /** Pictures added after this moment (seconds) are new. */
        val autoSendSinceSec: Flow<Long> get() = store.data.map { it[autoSendSinceKey] ?: 0L }

        /** Turning it on starts from now, so old pictures are not sent. */
        suspend fun setAutoSendEnabled(enabled: Boolean) {
            store.edit {
                it[autoSendEnabledKey] = enabled
                if (enabled) it[autoSendSinceKey] = System.currentTimeMillis() / 1000
            }
        }

        suspend fun setAutoSendFolder(
            name: String,
            on: Boolean,
        ) {
            store.edit { prefs ->
                val current = prefs[autoSendFoldersKey] ?: emptySet()
                prefs[autoSendFoldersKey] = if (on) current + name else current - name
            }
        }

        suspend fun setAutoSendAutomatic(automatic: Boolean) {
            store.edit { it[autoSendAutomaticKey] = automatic }
        }

        suspend fun setAutoSendSsid(ssid: String?) {
            store.edit { if (ssid.isNullOrBlank()) it.remove(autoSendSsidKey) else it[autoSendSsidKey] = ssid }
        }

        suspend fun setAutoSendOnlyWhileCharging(on: Boolean) {
            store.edit { it[autoSendChargingKey] = on }
        }

        suspend fun setAutoSendDevice(deviceId: String?) {
            store.edit { if (deviceId == null) it.remove(autoSendDeviceKey) else it[autoSendDeviceKey] = deviceId }
        }

        suspend fun setAutoSendSinceSec(seconds: Long) {
            store.edit { it[autoSendSinceKey] = seconds }
        }

        /** Send one-time codes from texts and chosen apps to the laptop clipboard. Off by default. */
        val otpEnabled: Flow<Boolean> get() = store.data.map { it[otpEnabledKey] ?: false }

        suspend fun setOtpEnabled(enabled: Boolean) {
            store.edit { it[otpEnabledKey] = enabled }
        }

        /** Scan received texts for codes. On by default, but nothing happens until [otpEnabled] is on. */
        val otpSms: Flow<Boolean> get() = store.data.map { it[otpSmsKey] ?: true }

        suspend fun setOtpSms(enabled: Boolean) {
            store.edit { it[otpSmsKey] = enabled }
        }

        /** Package names whose notifications are scanned for codes. Empty by default. */
        val otpApps: Flow<Set<String>> get() = store.data.map { it[otpAppsKey] ?: emptySet() }

        suspend fun setOtpApp(
            packageName: String,
            enabled: Boolean,
        ) {
            store.edit { prefs ->
                val current = prefs[otpAppsKey] ?: emptySet()
                prefs[otpAppsKey] = if (enabled) current + packageName else current - packageName
            }
        }

        /** Device ids that receive codes. Empty means every connected, paired device. */
        val otpTargets: Flow<Set<String>> get() = store.data.map { it[otpTargetsKey] ?: emptySet() }

        suspend fun setOtpTargets(deviceIds: Set<String>) {
            store.edit { it[otpTargetsKey] = deviceIds }
        }

        /** Clear the laptop clipboard a minute after a code was sent. Off by default. */
        val otpAutoClear: Flow<Boolean> get() = store.data.map { it[otpAutoClearKey] ?: false }

        suspend fun setOtpAutoClear(enabled: Boolean) {
            store.edit { it[otpAutoClearKey] = enabled }
        }

        /** Name from the global device name, falling back to the model, filtered for the wire. */
        fun deviceName(): String {
            val raw = Settings.Global.getString(context.contentResolver, "device_name") ?: Build.MODEL
            return DeviceNameFilter.filter(raw).ifBlank { "Tandem" }
        }

        private companion object {
            val DEFAULT_SFTP_FOLDERS = setOf("DCIM", "Download", "Documents")
            const val DEFAULT_QUIET_START = 22 * 60
            const val DEFAULT_QUIET_END = 7 * 60
        }
    }
