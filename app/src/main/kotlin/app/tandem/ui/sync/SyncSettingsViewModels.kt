// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.core.data.NotifAppRuleDao
import app.tandem.core.data.NotifAppRuleEntity
import app.tandem.core.data.NotifDelivery
import app.tandem.core.data.SettingsStore
import app.tandem.core.policy.PauseReason
import app.tandem.core.policy.SyncPolicyMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OtpUiState(
    val enabled: Boolean = false,
    val sms: Boolean = true,
    val autoClear: Boolean = false,
    val apps: List<NotifAppRuleEntity> = emptyList(),
    val allowedApps: Set<String> = emptySet(),
)

/** One-time code relay settings. */
@HiltViewModel
class OtpSettingsViewModel
    @Inject
    constructor(
        private val settings: SettingsStore,
        rules: NotifAppRuleDao,
    ) : ViewModel() {
        val state: StateFlow<OtpUiState> =
            combine(
                combine(settings.otpEnabled, settings.otpSms, settings.otpAutoClear) { e, s, c -> Triple(e, s, c) },
                rules.observeAll(),
                settings.otpApps,
            ) { (enabled, sms, autoClear), apps, allowed ->
                OtpUiState(enabled, sms, autoClear, apps, allowed)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), OtpUiState())

        fun setEnabled(value: Boolean) = launch { settings.setOtpEnabled(value) }

        fun setSms(value: Boolean) = launch { settings.setOtpSms(value) }

        fun setAutoClear(value: Boolean) = launch { settings.setOtpAutoClear(value) }

        fun setApp(
            packageName: String,
            value: Boolean,
        ) = launch { settings.setOtpApp(packageName, value) }

        private fun launch(block: suspend () -> Unit) {
            viewModelScope.launch { block() }
        }
    }

data class MirroringUiState(
    val quietEnabled: Boolean = false,
    val quietStart: Int = 22 * 60,
    val quietEnd: Int = 7 * 60,
    val bundle: Boolean = false,
    val apps: List<NotifAppRuleEntity> = emptyList(),
)

/** Quiet hours, burst bundling and the per-app delivery mode of notifications. */
@HiltViewModel
class MirroringSettingsViewModel
    @Inject
    constructor(
        private val settings: SettingsStore,
        private val rules: NotifAppRuleDao,
    ) : ViewModel() {
        val state: StateFlow<MirroringUiState> =
            combine(
                settings.notifQuietEnabled,
                settings.notifQuietStart,
                settings.notifQuietEnd,
                settings.notifBundleBursts,
                rules.observeAll(),
            ) { quiet, start, end, bundle, apps -> MirroringUiState(quiet, start, end, bundle, apps) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), MirroringUiState())

        fun setQuietEnabled(value: Boolean) {
            viewModelScope.launch { settings.setNotifQuietEnabled(value) }
        }

        fun setQuietHours(
            start: Int,
            end: Int,
        ) {
            viewModelScope.launch { settings.setNotifQuietHours(start, end) }
        }

        fun setBundle(value: Boolean) {
            viewModelScope.launch { settings.setNotifBundleBursts(value) }
        }

        fun setDelivery(
            packageName: String,
            delivery: NotifDelivery,
        ) {
            viewModelScope.launch { rules.setDelivery(packageName, delivery) }
        }
    }

data class SyncPolicyUiState(
    val enabled: Boolean = false,
    val threshold: Int = 15,
    val batterySaver: Boolean = true,
    val metered: Boolean = false,
    val paused: PauseReason? = null,
    val manual: Boolean = false,
)

/** Pause background sync on low battery, Battery Saver or a metered network, or by manual Battery saver mode. */
@HiltViewModel
class SyncPolicyViewModel
    @Inject
    constructor(
        private val settings: SettingsStore,
        monitor: SyncPolicyMonitor,
    ) : ViewModel() {
        val state: StateFlow<SyncPolicyUiState> =
            combine(
                combine(settings.syncPolicyEnabled, settings.syncBatteryThreshold) { e, t -> e to t },
                combine(settings.syncPauseOnBatterySaver, settings.syncPauseOnMetered) { s, m -> s to m },
                monitor.pause,
                settings.batterySaverMode,
            ) { (enabled, threshold), (saver, metered), paused, manual ->
                SyncPolicyUiState(enabled, threshold, saver, metered, paused, manual)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), SyncPolicyUiState())

        fun setEnabled(value: Boolean) {
            viewModelScope.launch { settings.setSyncPolicyEnabled(value) }
        }

        fun setManual(value: Boolean) {
            viewModelScope.launch { settings.setBatterySaverMode(value) }
        }

        fun setThreshold(percent: Int) {
            viewModelScope.launch { settings.setSyncBatteryThreshold(percent) }
        }

        fun setBatterySaver(value: Boolean) {
            viewModelScope.launch { settings.setSyncPauseOnBatterySaver(value) }
        }

        fun setMetered(value: Boolean) {
            viewModelScope.launch { settings.setSyncPauseOnMetered(value) }
        }
    }

data class LaptopAlertUiState(
    val enabled: Boolean = false,
    val threshold: Int = 15,
)

/** Warn when the laptop's battery runs low. */
@HiltViewModel
class LaptopAlertViewModel
    @Inject
    constructor(
        private val settings: SettingsStore,
    ) : ViewModel() {
        val state: StateFlow<LaptopAlertUiState> =
            combine(settings.laptopAlertEnabled, settings.laptopAlertThreshold) { enabled, threshold ->
                LaptopAlertUiState(enabled, threshold)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), LaptopAlertUiState())

        fun setEnabled(value: Boolean) {
            viewModelScope.launch { settings.setLaptopAlertEnabled(value) }
        }

        fun setThreshold(percent: Int) {
            viewModelScope.launch { settings.setLaptopAlertThreshold(percent) }
        }
    }

private const val STOP_MS = 5_000L
