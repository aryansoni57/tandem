// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.reach

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import app.tandem.core.data.SettingsStore
import app.tandem.core.device.DeviceManager
import app.tandem.core.policy.BatterySaver
import app.tandem.core.trust.TrustStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton

/** Whether a VPN is up on this phone. Read from the system: it does not look at which VPN it is. */
@Singleton
class VpnMonitor
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val state = MutableStateFlow(false)
        val up: StateFlow<Boolean> = state.asStateFlow()
        private val networks = HashSet<Network>()
        private var started = false

        @Synchronized
        fun start() {
            if (started) return
            started = true
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_VPN).build()
            runCatching {
                manager.registerNetworkCallback(
                    request,
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) = change { it.add(network) }

                        override fun onLost(network: Network) = change { it.remove(network) }
                    },
                )
            }
        }

        private fun change(edit: (MutableSet<Network>) -> Unit) {
            synchronized(networks) {
                edit(networks)
                state.value = networks.isNotEmpty()
            }
        }
    }

/** What a reconnect try did. */
data class ReconnectResult(
    /** How many addresses were tried. Zero means there was none to try. */
    val tried: Int,
    val vpnUp: Boolean,
)

/**
 * Reaches paired laptops that are not on the local network, over a VPN such as Tailscale or WireGuard.
 *
 * While a VPN is up and a paired laptop is not connected, the phone sends its identity to the addresses
 * the user typed and to the last address each laptop was seen at, with longer and longer waits. The laptop
 * then connects back over the VPN. Nothing is tried while no VPN is up. The usual protections stay:
 * a paired laptop must show its pinned certificate, and an unknown device still needs the user to accept.
 */
@Singleton
class RemoteReach
    @Inject
    constructor(
        private val devices: DeviceManager,
        private val trust: TrustStore,
        private val settings: SettingsStore,
        private val vpn: VpnMonitor,
        private val batterySaver: BatterySaver,
    ) {
        private var started = false

        @Synchronized
        fun start(scope: CoroutineScope) {
            if (started) return
            started = true
            vpn.start()
            scope.launch { settings.customIps.collect { refresh() } }
            scope.launch { watchVpn() }
        }

        @OptIn(ExperimentalCoroutinesApi::class)
        private suspend fun watchVpn() {
            vpn.up.collectLatest { up ->
                if (!up) return@collectLatest
                val backoff = ReachBackoff()
                while (true) {
                    if (!batterySaver.on.value && anyPairedAway()) devices.probe(refresh())
                    delay(backoff.next())
                }
            }
        }

        /** The user's "Reconnect remote" button. Tries now, VPN or not. */
        suspend fun reconnectNow(): ReconnectResult {
            val plan = refresh()
            devices.probe(plan)
            return ReconnectResult(plan.size, vpn.up.value)
        }

        /** The addresses to try, also given to the device manager so it accepts a laptop that answers from them. */
        private suspend fun refresh(): List<InetAddress> {
            val plan = ReachPlanner.plan(settings.customIps.first(), trust.all().map { it.lastAddress })
            devices.setLearnedAddresses(plan.toSet())
            return plan
        }

        private fun anyPairedAway(): Boolean =
            devices.deviceStates.value.any { it.paired && !it.reachable } ||
                trust.all().any {
                        entity ->
                    devices.deviceStates.value.none { it.deviceId == entity.id && it.reachable }
                }
    }
