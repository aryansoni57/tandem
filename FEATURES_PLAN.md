# Tandem feature plan (features 1-12)

Out of scope: Wear OS companion, phone-as-webcam.

Constraint: the desktop is stock `kdeconnect-kde`. `Capabilities.canSend` drops packet types the peer did not advertise. Every feature below reuses existing desktop packet types or runs only on the phone. No new `tandem.*` wire types.

## Phase 0: shared foundations (do first, one PR each)

| Item | Work | Unblocks |
|---|---|---|
| 0.1 `lockdevice` plugin | `plugins/lockdevice/`: outgoing `kdeconnect.lock.request`, incoming `kdeconnect.lock`. Expose `isLocked` StateFlow per device. | 3, 8 |
| 0.2 `systemvolume` sender | `plugins/systemvolume/`: outgoing `kdeconnect.systemvolume.request`, incoming `kdeconnect.systemvolume`. | 3 |
| 0.3 `runcommand.output` | Add `kdeconnect.runcommand.output` to `RunCommandPlugin.incoming`, new body class in `protocol/body/`. | 5 |
| 0.4 Send gate | One `SendPolicy` hook in `PluginContext.send` (default allow). Features 10 and 11 plug in here. | 10, 11 |
| 0.5 Single Room migration | One schema bump in `TandemDatabase.kt` adding `MacroEntity`, `RuleEntity`, `ActivityEntity`, `SentMediaEntity`, plus `expiresAt` and `allowedPlugins` on `TrustedDeviceEntity`. Export schema JSON, add migration test. | 2, 3, 6, 9, 11 |
| 0.6 Glance and tile infra | Add Glance dependency, `TileService` base, shortcut helper, and a foreground-safe entry point in `ConnectionService` for "run action now". | 2, 8 |

Done when: each item builds, unit tests pass, mockpeer test shows the packet reaching the peer.

## Phase 1: small, high value (S effort, parallel-safe)

### 1. OTP relay
1. `protocol/.../otp/OtpExtractor.kt`: pure JVM. Keyword window ("code", "OTP", "verification", localized) plus 4-8 char code. Reject phone numbers, amounts, dates.
2. `plugins/otp/OtpRelay.kt`: fed by `NotificationBridge` and `plugins/sms/AndroidSms.kt`. Sends `kdeconnect.clipboard {"content": code}` via the `ClipboardSync` send path. Must bypass `ClipHistory.record`.
3. `SettingsStore`: `otpRelayEnabled` (default off), `otpSources` (SMS plus app allowlist), `otpTargetDevices`.
4. UI: "One-time codes" card in `ui/sync/SyncScreen.kt`. Local heads-up "Code sent to <laptop>" with Undo (sends empty content).
5. Optional auto-clear after 60 s, only if the last sent value is unchanged. Off by default.
6. Tests: 40+ message corpus unit test, plugin test asserting one clipboard packet and zero history writes, `tools/tests/test_otp.py` mockpeer test.

### 4. Smart notification mirroring
1. Extend `NotifAppRule` with `mode` (always, only-when-locked, never) and quiet-hours window.
2. `NotificationBridge`: skip when screen on and unlocked (`KeyguardManager`, `PowerManager`) unless rule is "always". Bundle bursts from one app within N seconds into one summary packet.
3. UI: per-app mode picker and quiet-hours setting in the notifications screen.
4. Tests: bridge unit tests with fake keyguard state, burst bundling, always override.

### 5. Command output viewer
1. Handle `kdeconnect.runcommand.output` (0.3) in `RunCommandPlugin`. Truncate to 64 KB.
2. `RunCommandsScreen`: result sheet after run, "pin as status card" option that re-runs on screen open.
3. Degrade quietly when the desktop sends no output.
4. Tests: body parsing, truncation, mockpeer replay of an output packet.

### 6. Activity log
1. Hook in `PluginHost` writing `ActivityEntity(deviceId, pluginId, packetType, direction, ts)`. Metadata only, never payloads.
2. Retention cap (default 30 days or 5000 rows), pruned by WorkManager.
3. `ui/security/ActivityScreen.kt`: per-device list, filter by plugin, clear button.
4. Tests: logging on handle, no payload leakage, pruning.

### 10. Battery- and network-aware sync policy
1. `core/SyncPolicy`: inputs are battery level, Battery Saver, metered network. Settings: per-feature threshold (clipboard, notifications, auto-send).
2. Install as the `SendPolicy` (0.4). Blocked sends are dropped, not queued, for clipboard and notifications.
3. UI: a status chip on the device screen ("Notifications paused: battery 14%") and a settings section.
4. Tests: policy matrix unit tests, chip state.

## Phase 2: surfaces and input (needs Phase 0.6)

### 2. Macro deck
1. `core/data`: `MacroEntity(id, deviceId?, label, icon, steps JSON)`. Steps: `Keys`, `Text`, `Command(runcommandKey)`, `Media`, `Delay`.
2. `protocol/body/MousepadBody.kt`: combo builder, map key names to KDE `specialKey` codes.
3. `plugins/mousepad/MacroRunner.kt`: sequential, cancellable, about 20 ms between keys, through `MousepadSender`, `RunCommandPlugin`, MPRIS sender.
4. `ui/remote/DeckScreen.kt`: grid, edit mode with step builder, presets (copy, paste, undo, new tab, `Print`, `Super+L`). New tab in `RemoteScreen`.
5. Surfaces: `DeckTileService` (up to 3 tiles, each bound to a macro), Glance `DeckWidget`, dynamic app shortcuts.
6. Safety: `Text` steps flagged sensitive and never logged. `Command` steps confirmed via `CommandClassifier`/`CommandConfirm`.
7. Tests: runner order, delay and cancel with fake sender; mockpeer asserts exact `mousepad.request` bodies; screenshot test.

### 7. Voice dictation
1. Mic button on `RemoteScreen`. `SpeechRecognizer` with `EXTRA_PREFER_OFFLINE`, show whether recognition is on-device.
2. Stream final text as `mousepad.request {"key": ...}` through `MousepadSender`, chunked.
3. Needs `RECORD_AUDIO` runtime permission flow.
4. Tests: chunking and non-ASCII handling against mockpeer, recognizer behind an interface with a fake.

### 8. Laptop status widget and alerts
1. Aggregate laptop state in `DeviceManager`: battery (from desktop), `isLocked` (0.1), MPRIS now playing.
2. Glance `LaptopStatusWidget` (battery, charging, locked, track).
3. Optional "laptop below N%" local notification, with hysteresis so it fires once per drop.
4. Tests: state aggregation, alert hysteresis.

## Phase 3: automation and media (depends on Phases 0 and 2)

### 3. Rules engine
1. `core/automation/`: sealed `Trigger` (`DeviceConnected`, `DeviceDisconnected`, `WifiSsid`, `Charging`, `BatteryBelow`, `PhoneLocked`, `CallStarted`, `TimeWindow`), `Condition`, `Action` (`LockLaptop`, `PauseLaptopMedia`, `SetLaptopVolume`, `RunCommand`, `Ping`, `RunMacro`, `SetSync`).
2. `RuleEngine`: collects flows from `DeviceManager.deviceStates`, `ConnectivityManager`, battery and screen broadcasts, `CallEvents`. Debounced, loop guard (one fire per trigger event).
3. Event-driven only, no polling. Time triggers use inexact `AlarmManager` alarms.
4. `RuleEntity` persistence. UI: `ui/automation/RulesScreen.kt`, `RuleEditor.kt`, templates ("Pause laptop music on call", "Lock laptop when I leave", "Mute laptop at night").
5. Important limit: `DeviceDisconnected` can only fire phone-side actions, because the link is already gone. "Lock when I leave" must trigger on phone locked plus leaving home SSID, while the link still works.
6. Tests: JVM engine tests with fake flows and action sink (fire, debounce, loop guard); mockpeer test connect event to `lock.request`; manual check with `kdeconnect-cli`.

### 9. Auto-send photos and screenshots
1. `MediaStore` `ContentObserver` in a WorkManager job, folder opt-in (Camera, Screenshots). `SentMediaEntity` dedupes by URI plus size.
2. Send via `ShareSender` (`share.request` with payload). Conditions: chosen device, home SSID, charging.
3. Modes: automatic, or notification with "Send to laptop" action.
4. Handle Android 14 partial photo access (`READ_MEDIA_VISUAL_USER_SELECTED`).
5. Tests: dedup, condition gating, mockpeer receives the file payload.

## Phase 4: security and reach

### 11. Guest and time-limited pairing, per-device scopes
1. `TrustedDeviceEntity.expiresAt`, `allowedPlugins`. Pairing UI: "Guest pair" (1 h, 1 day, custom) and a plugin checklist.
2. Enforce at the plugin-load decision (`Capabilities.shouldLoad` caller in core) and as a `SendPolicy`. Expiry job unpairs and drops the cert.
3. Limit to document: enforced on the phone only, the desktop still lists the pairing.
4. Tests: expiry, scope filtering, restart persistence.

### 12. Off-LAN reach via VPN peers
1. Store last-known IPs per device. On `NetworkMonitor` change, try saved addresses, plus tailnet addresses the user enters.
2. "Reconnect remote" button. Keep TLS certificate pinning, never accept a new cert on this path.
3. Probe with backoff, only while a VPN interface is up, to protect battery.
4. Tests: address ordering and backoff unit tests, pinning rejection test.

## Order and dependencies

1. Phase 0 (0.1 to 0.6).
2. Phase 1 features 1, 4, 5, 6, 10 in parallel.
3. Phase 2: 2 first (runner reused by 3), then 7 and 8.
4. Phase 3: 3, then 9.
5. Phase 4: 11, then 12.

## Cross-cutting rules
- Every feature is opt-in and off by default when it reads message content or sends data automatically.
- Clipboard, OTP and `Text` macro content never goes to logs or the activity table.
- Each feature ships with JVM tests, a mockpeer packet assertion, and a line in README or docs.
- Reference code in `reference/` is read-only, never copied (GPL-3.0, PLAN.md section 8).
