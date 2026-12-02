# Tandem: user-facing features

Source: `app/`, `plugins/`, `core/`, `protocol/`, `sftp/`, `README.md`. Tandem is an Android client for the KDE Connect protocol (v8), paired with a desktop running stock `kdeconnect-kde`. IDs (F01...) are referenced from the mockup (`data-feature` attributes).

## Devices and pairing
- F01 Discover desktops on the same Wi-Fi automatically (UDP broadcast plus mDNS/NSD).
- F02 Device list with status: paired and reachable, reachable not paired, paired offline, nearby.
- F03 Device type icon (laptop, desktop, phone, tablet) and paired/online badge.
- F04 Refresh the device list.
- F05 Request pairing with a device.
- F06 Pairing code: 8-character verification code shown on both screens to compare.
- F07 Certificate SHA-256 fingerprint shown in the pairing sheet.
- F08 Accept or reject an incoming pairing request (in-app sheet).
- F09 Incoming pairing request notification with Accept and Reject buttons.
- F10 Unpair a device.
- F11 Supported desktop platforms shown: Linux, Windows, macOS.
- F12 Empty state when no device is found (same Wi-Fi hint).

## Connection and security
- F13 End-to-end TLS encrypted link, with TLS version shown.
- F14 Verified fingerprint card: the code matches the one on the paired laptop.
- F15 Connected status line (connected, Wi-Fi, encrypted / not connected).
- F16 Runs in the background as a foreground service; reconnects after a reboot.

## Onboarding
- F17 Permission setup: allow notifications.
- F18 Permission setup: turn off battery optimization.
- F19 Permission setup: local network access (Android 17+).

## Home
- F20 Connected laptop summary: name, connection status, laptop battery level and charging.
- F21 Quick action: Send file.
- F22 Quick action: Clipboard.
- F23 Quick action: Trackpad.
- F24 Quick action: Lock laptop.
- F25 Now playing card for laptop media with play/pause.
- F26 Today list of recent transfers.
- F27 Send button (opens sending a file/link).

## Ping
- F28 Ping the laptop from the device screen.
- F29 Receive a ping from the laptop as a "Ping from ..." notification.

## Battery
- F30 Phone sends its battery level, charging state and low-battery flag to the laptop, on connect and on change.
- F31 Show the laptop's battery level, charging and low state.

## Lock
- F32 Lock the laptop from the phone.
- F33 Show the laptop's lock state ("Laptop locked").

## Find my device
- F34 Ring the laptop (laptop plays its find-this-device sound); message when the laptop cannot ring.
- F35 Laptop rings the phone: full volume on the alarm stream even on silent, vibration, flashlight blink.
- F36 Full-screen "Laptop is looking for this phone" screen, shown over the lock screen.
- F37 Stop ringing by button, swipe, notification action, or a second ring from the laptop; auto-stop after 3 minutes.

## Share and transfers
- F38 "Send with Tandem" in the Android share sheet: pick a device, offline devices dimmed and disabled.
- F39 Direct share shortcuts for paired devices.
- F40 Send one or many files to the laptop.
- F41 Send shared text to the laptop.
- F42 Send a link to open on the laptop (link field with validation).
- F43 Receive files from the laptop into Downloads/Tandem, with a notification to open them.
- F44 Receive a link from the laptop (opened from the notification).
- F45 Receive text from the laptop (copy to clipboard).
- F46 Transfer list with direction, size, time and progress percent.
- F47 Cancel a running transfer.
- F48 Failed and cancelled transfer states.

## Phone storage on laptop (SFTP)
- F49 Let the laptop browse phone files (toggle), mounted as ~/Phone over SFTP with a one-time password.
- F50 Storage usage: used and total GB.
- F51 Choose shared folders: add a folder, stop sharing a folder.
- F52 "All files access" prompt when the permission is missing.

## Clipboard
- F53 Automatic two-way clipboard sync (auto-sync toggle).
- F54 Send current clipboard to all connected devices (button).
- F55 Quick-settings tile: Send clipboard.
- F56 Receive a file copied on the laptop onto the phone clipboard.
- F57 Clipboard history list with source (from laptop / from phone) and time.
- F58 Search clipboard history.
- F59 Filter history: All, From laptop, From phone.
- F60 Copy a history item back to the phone clipboard.

## Notification sync
- F61 Show phone notifications on the laptop (master toggle), with app icons.
- F62 Only when screen is off (avoid double alerts).
- F63 Per-app on/off list, grouped by category chips (Messaging, Work, Shopping).
- F64 Reply to a chat notification from the laptop.
- F65 Run a notification's action buttons from the laptop.
- F66 Dismissal syncs both ways.
- F67 Missed notifications resent once when the laptop reconnects.
- F68 Notification access prompt ("Open settings").

## Calls and SMS
- F69 Text from laptop: the laptop reads conversations and sends SMS through the phone (toggle).
- F70 Incoming call alerts on the laptop: ringing, talking, missed call, with contact name (toggle).
- F71 Mute the phone ringer from the laptop.
- F72 Pause the laptop's media while a call rings (toggle).
- F73 "Handled on laptop today" list (SMS, missed calls, messages).
- F74 Permission prompts for SMS and for phone/call log/contacts.

## Remote input
- F75 Trackpad: slide to move the pointer.
- F76 Tap to click, tap twice to double-click.
- F77 Two-finger scroll.
- F78 Hold then drag (drag and drop).
- F79 Left, Middle and Right buttons.
- F80 Pointer speed slider.
- F81 Keyboard mode: type text on the laptop, new line sends Enter.
- F82 Modifiers held with the next key: Ctrl, Alt, Shift, Super.
- F83 Special keys: Esc, Tab, Enter, Backspace, Delete, arrows, Home, End, Page Up, Page Down.

## Media control
- F84 Now playing on laptop: title, artist, player name.
- F85 Play/pause, previous, next.
- F86 Seek with a position slider; position advances every second while playing.
- F87 Player volume slider.
- F88 Switch between multiple laptop players (chips).
- F89 Media card in the phone's quick settings / lock screen with play, pause, previous, next, seek.
- F90 "Nothing playing" state.

## Presenter
- F91 Start slideshow (F5) and End slideshow (Esc).
- F92 Back and Next slide (Page Up / Page Down).
- F93 Volume keys change slides while the screen is open.
- F94 Laser pointer: hold and turn the phone (gyro) to aim a dot on the laptop; drag fallback without a sensor.
- F95 Slide counter (counted from keys sent).
- F96 Presentation timer with reset.

## Run commands
- F97 List the commands set up on the laptop, with icons.
- F98 Run a command; "sent to laptop" confirmation.
- F99 Confirm dialog for destructive commands (shutdown, reboot, logout, rm -rf).
- F100 Add commands on laptop (opens the desktop's dialog).
- F101 Refresh the list; empty state when none or disconnected.
- F102 Receive command output from the laptop (plugin handles `runcommand.output`).

## Laptop system volume
- F103 Laptop audio outputs (sinks) with volume, mute and enabled state, kept in sync (plugin `systemvolume`).

## Not included (in code only as sample data or placeholders)
- Connection routes / VPN picker, browser extension switches, latency metric: `FakeConnectionSource`, no plugin.
- Laptop battery history chart: `SampleData.batteryHistory`, not stored.
- Album art, shuffle, loop: README says not supported.
- MMS attachments: plugin ignores `sms.request_attachment`.

# Added from FEATURES_PLAN.md (features 1 to 12)

Status: all 12 plan features have code in the app (`plugins/otp`, `plugins/macro`, `plugins/automation`, `plugins/status`, `core/trust/GuestAccess.kt`, `core/reach/`, `app/autosend`, `app/widget`, `ui/deck`, `ui/automation`, `ui/security/Activity*`, `ui/remote/SpeechDictation.kt`, `ui/sync/SyncSettingsCards.kt`). Marked **built** below. None is plan-only. Not yet tested on a real desktop.

## One-time codes (plan 1) - built
- F104 Send one-time codes to the laptop clipboard (toggle, off by default).
- F105 Code sources: from texts, and from chosen apps (app picker).
- F106 "Code sent to laptop" notification with Undo, which clears the laptop clipboard; the code itself is never shown.
- F107 Clear after a minute, only if nothing else was copied since.

## Smarter notification mirroring (plan 4) - built
- F108 Per-app rules: content (sync, preview only, hidden) and delivery (default, always, only when locked).
- F109 Quiet hours (from, until); apps set to always still come through.
- F110 Bundle bursts from one app into a single summary.

## Command output (plan 5) - built
- F111 Output view with running, finished and failed (exit code) states, and a note when output was cut off (64 KB).
- F112 Pin a command as a status card that runs again when the screen opens.

## Activity log (plan 6) - built
- F113 Keep an activity log (toggle): packet types and times only, never contents, kept 30 days.
- F114 Per-laptop activity list, filter by feature, clear the log for a laptop.

## Battery and data policy (plan 10) - built
- F115 Pause sync when needed: battery threshold, in Battery Saver, on metered networks. Things you start yourself still go through.
- F116 Status line: "Paused: battery is low" or "Sync is running".

## Macro deck (plan 2) - built
- F117 Macro deck: grid of macros, run one, running state with Stop, "stopped at step N" error.
- F118 Macro editor: name, steps (keys with modifiers, text, laptop command, media, delay), move up or down, remove, presets (Copy, Paste, Undo, New tab, Close tab, Screenshot, Lock screen, Play / pause).
- F119 Safety: warning on text steps (stored as plain text), confirm before a macro that runs a shutdown or logout command.
- F120 Macros outside the app: Quick Settings tiles Deck 1 to 3, a home-screen deck widget, and app shortcuts.

## Voice dictation (plan 7) - built
- F121 Dictate button on the keyboard: types speech on the laptop, says whether speech stays on the phone, and explains errors (no service, no speech, needs network, microphone permission).

## Laptop status (plan 8) - built
- F122 Laptop status home-screen widget: battery, charging, locked, now playing.
- F123 Laptop battery alert: warn once when the laptop drops below a chosen level.

## Rules (plan 3) - built
- F124 Rules list with on/off switches, and templates (Pause laptop music on call, Lock laptop when I leave, Lock laptop when phone is locked for 5 min, Mute laptop at night).
- F125 Rule editor: When (laptop connects or disconnects, join or leave Wi-Fi, charging, battery low, screen off, screen off for a while, call comes in, time of day), Only if (a laptop is connected, between times), Then (lock laptop, pause media, ping, set volume, run macro, run command).
- F126 Rule safety notes: disconnect can change phone settings only; risky commands never run from a rule; Wi-Fi names need location access.

## Auto-send pictures (plan 9) - built
- F127 Send new pictures to the laptop (toggle) from Camera and Screenshots; older pictures are not sent.
- F128 Send without asking, or a notice with a Send button; only while charging; only on one Wi-Fi; note on selected-photos access.

## Guest pairing (plan 11) - built
- F129 Guest access: pairing ends after 1 hour, 1 day, 1 week, or no limit.
- F130 Limit what a device can use (feature checklist), with its status shown on the device ("Guest pairing. Ends ...").

## Reach the laptop away from home (plan 12) - built
- F131 VPN addresses for a laptop (Tailscale or WireGuard IP), with validation.
- F132 Reconnect remote button, VPN on/off status, and the rule that the laptop must show the paired certificate.
