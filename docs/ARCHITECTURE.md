# Tenda F6 Manager — Finalized Android App Architecture

## 1. Tech Stack
- **Language & UI:** Kotlin, Jetpack Compose, Material 3 (Clean modern English UI with dark/light theme support)
- **Architecture:** MVVM + Repository + Single-Source Router Client
- **Networking:** OkHttp 4 + Retrofit/Serialization (`kotlinx.serialization`) with custom **Router Session & Rate-Limit Layer**
- **Local Storage:**
  - Android Keystore / `EncryptedSharedPreferences` for router IP & admin password
  - Room Database for Known/Trusted Devices, Automation Rules, and Automation/Alert Execution Logs
  - Jetpack DataStore for user preferences & quick-mode presets
- **Background & Automation:** `WorkManager` + optional Foreground Service (for fast unknown-device polling) + `NotificationCompat` with direct action buttons

## 2. Core Engineering Safeguards (Budget-Router Safe)
1. **Serialized Single-Lane Request Queue:**
   - All router HTTP calls pass through a Mutex-guarded dispatcher with a minimum `350ms` inter-request cooldown and `Connection: close` stability handling so the F6's GoAhead server never hangs or drops requests.
2. **Smart Auto-Reauthentication & Slot Protection:**
   - Intercepts `<!DOCTYPE` HTML redirects or empty `{}` responses, transparently logs in once with stored credentials, and retries the request.
   - Tracks `errCode` `2`/`3` (4-admin limit) and `10..14` (lockout warning — immediately stops retries so it never locks the router for 3 minutes).
   - Optional "Clean Logout on Background" setting to free admin session slots for web users.
3. **Network-Aware Polling:**
   - Live polling (every 4s on Dashboard/Devices) automatically pauses when app goes to background or phone is not on the local/configured subnet.
4. **Destructive Action Guards:**
   - Explicit confirmation dialogs for Reboot, Factory Reset (2-step confirm), Wi-Fi Disable / SSID-Password change, LAN IP / DHCP change, Mode Switch, and Device Blocking.

## 3. App Navigation & Screen Map (100% Feature Parity)
1. **Setup / Login Screen:** Router IP auto-discovery (gateway detection + manual IP), password save, connection & version verification.
2. **Dashboard (Home):**
   - Connection hero card (Online/Offline status, ISP/WAN IP, Uptime, Operating Mode badge)
   - Live Down/Up speed card + active device count
   - **1-Tap Quick Actions:** Guest Wi-Fi toggle, "Limit All Guests" quick mode, Wi-Fi On/Off, Reboot (guarded)
   - Quick summary of unknown devices or recent automation events
3. **Devices (Users & Bandwidth):**
   - Live list of connected devices (Custom Name/Alias, Hostname, IP, MAC, Wi-Fi/Wired icon, Connected Time, Live Up/Down speed)
   - Per-device controls: Rename, Speed Limit presets (128/256/512 KB/s, Custom, Unlimited) + Upload cap, Block/Unblock switch (with 10-device blacklist / 20-QoS counter)
   - Blocked Devices section with 1-tap Unblock
   - "Trust Device" toggle for Unknown Device Alerts
4. **Automation Hub:**
   - **Unknown Device Watcher:** Instant notification when a new MAC joins; Trust/Block actions from notification
   - **1-Tap Speed Profiles:** e.g. "Fair Bandwidth Mode" (cap non-VIP devices) / "Restore All Unlimited"
   - **Scheduled Tasks:** Custom App-side Auto-Reboot / Wi-Fi On-Off schedules + direct control of Router's built-in **Wi-Fi Off Schedule** and **2:00–5:30 AM Auto-Maintenance**
5. **Wi-Fi & Network:**
   - Primary Wi-Fi, Hidden SSID, Security Mode, Guest / Multi-SSID, WPS (PBC + PIN), Channel/Mode/Bandwidth, Signal Strength
   - Operating Mode (Router / WISP / Universal Repeater / AP) + Upstream Wi-Fi Scanner
   - Internet Setup (PPPoE / DHCP / Static IP) + MAC Clone
6. **More / Advanced & System:**
   - MAC Filter (Blacklist / Whitelist + "Whitelist all online"), IP-MAC Binding, Port Forwarding, DDNS, DMZ, UPnP, PING WAN, AP Isolation, Parental Controls (URL & time rules)
   - LAN & DHCP Server, WAN MTU/Port Speed, Remote Web Management, Time Zone, Admin Password
   - Backup/Restore Config (`.cfg`), System Log Viewer/Export (`.log`), Firmware Upgrade, Reboot, Factory Reset
