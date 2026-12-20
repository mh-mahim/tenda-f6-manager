<div align="center">
  <img src="docs/logo.png" alt="Tenda F6 Manager Logo" width="120" />
  <h1>Tenda F6 Manager</h1>
  <p><strong>A modern, fast, open-source Android controller for the Tenda F6 Wi-Fi router — because the official Tenda app doesn't support it.</strong></p>

  <p>
    <a href="https://github.com/mh-mahim/tenda-f6-manager/releases/latest">
      <img src="https://img.shields.io/github/v/release/mh-mahim/tenda-f6-manager?style=for-the-badge&color=FE7200&label=Download%20App" alt="Download App" />
    </a>
    <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin & Jetpack Compose" />
    <img src="https://img.shields.io/badge/License-MIT-434466?style=for-the-badge" alt="MIT License" />
    <img src="https://img.shields.io/badge/Made%20with-Antigravity-4285F4?style=for-the-badge&logo=google&logoColor=white" alt="Made with Antigravity" />
  </p>
</div>

---

## 📱 Screenshots

<div align="center">
  <table>
    <tr>
      <td align="center"><strong>Home Dashboard</strong></td>
      <td align="center"><strong>Connected Devices</strong></td>
      <td align="center"><strong>Settings Hub</strong></td>
    </tr>
    <tr>
      <td><img src="docs/screenshots/home.jpg" alt="Home Dashboard" width="240" /></td>
      <td><img src="docs/screenshots/devices.jpg" alt="Connected Devices" width="240" /></td>
      <td><img src="docs/screenshots/settings.jpg" alt="Settings Hub" width="240" /></td>
    </tr>
  </table>
</div>

---

## ⬇️ Download & Quick Start (For Users)

<div align="center">
  <a href="https://github.com/mh-mahim/tenda-f6-manager/releases/latest">
    <img src="https://img.shields.io/badge/Download_App-Latest_Release_(APK)-FE7200?style=for-the-badge&logo=android&logoColor=white" alt="Download App" />
  </a>
</div>

<br />

1. Click [**Download App**](https://github.com/mh-mahim/tenda-f6-manager/releases/latest) above to open the latest GitHub Release and download the `.apk` file.
2. Connect your phone to your **Tenda F6 Wi-Fi**.
3. Open the APK and allow **Install unknown apps** if Android asks.
4. Launch the app — it **auto-detects your router IP**, checks whether it's locked or freshly factory-reset, and connects securely!
   - Password is encrypted on your phone with **Android Keystore (AES-256-GCM)** — never sent anywhere else.

---

## ✨ Features

### Core Control (Full Web Admin Replacement)
- **Live Dashboard:** Real-time download/upload speeds, uptime, WAN status, connected device count, and live traffic curve.
- **Connected Devices:** Rename devices, mark VIP/Trusted, block/unblock (with safety confirmation), and set per-device upload/download speed limits.
- **1-Tap Fair Mode:** Instantly throttle non-VIP devices when everyone is downloading at once.
- **Dedicated, Focused Settings Pages:** Every option opens only its own clean screen — never a cluttered web panel:
  - **Wi-Fi:** Primary Wi-Fi Setup, Guest Wi-Fi, Signal Strength (**Hidden feature**), Channel Optimizer (`2.4GHz` scan & recommend `1/6/11`), WPS, and Wi-Fi Sleep Schedule (with floating clock picker & weekday pills).
  - **Internet & Security:** Operation Modes (Router, WISP, Universal Repeater, AP), PPPoE/DHCP/Static WAN, MAC Filter, **Parental Controls** (**Hidden feature** — floating time picker + URL filter), IP-MAC Binding (device picker + locked 3-octet prefix), Port Forwarding, DDNS, DMZ, UPnP, PING WAN, AP Isolation.
  - **System:** Admin Password, LAN & DHCP, WAN Parameters (MTU, MAC Clone), Remote Web Admin, Date & Time, Local Config Backup & Restore, Reboot & Factory Reset (with typed `RESET` confirmation).
- **Post-Factory-Reset Quick Setup Wizard:** Automatically detects an unconfigured Tenda F6 after reset and guides you through initial setup right from your phone.

### Smart Automation & Extras
- **Unknown Device Alerts:** Safe background check (`15m` / `60s` Active Guard) with instant **Trust / Block** notification actions.
- **Dual Live Logging & ISP Downtime Tracker:** Local event timeline (ISP drops, router restarts, WAN IP changes) plus a safe `3s` live tail of `RouterSystem.log`.
- **Offline Wi-Fi & Guest QR Share:** Share Primary or Guest Wi-Fi offline without typing passwords.
- **Auto Local Config Snapshots:** Saves a local `RouterCfm.cfg` backup automatically before risky actions (mode switch, LAN IP change, factory reset).
- **Fast Native Feel:** Instant cached opens, preserved scroll positions, real-time Wi-Fi switch online/offline detection, smooth slide transitions, System/Light/Dark themes, and subtle haptic feedback.

---

## 🔄 Router Compatibility

- **Primary (100% Tested):** **Tenda F6 (`V12.02.01.73_multi`)**
- **Possibly Compatible (Use Caution):** Older Tenda eCos/Reasy routers using similar `/login/Auth` + `/goform/*` endpoints (e.g., **F3, N301**, some older **F9 / AC6 / AC10** firmware).
  - Always test **read-only first** and save a router backup before modifying settings on another model.
- **Not Supported:** Newer Tenda models supported by the official Tenda WiFi app (different API/auth), dual-band 5GHz controls, or Mesh/Nova systems.

---

## 🛠️ Technical Details (For Developers & Forkers)

### Why This App Doesn't Freeze Budget Routers
Budget eCos/GoAhead routers crash under parallel HTTP requests. This app enforces strict protection:
- **Single-lane serialized queue** (`RouterRequestQueue`) with `>= 400ms` minimum gap between calls.
- **`Connection: close`** on every HTTP call to avoid GoAhead socket stalls.
- **Exponential circuit breaker** (`RouterSafetyBreaker`: `15s → 60s → 5m`) on consecutive timeouts.
- **Instant Wi-Fi switch monitor** (`WifiNetworkGuard` using `ConnectivityManager.NetworkCallback` + `1200ms` TCP reachability probe).
- **Stale-While-Revalidate (SWR) cache** in `RouterRepository` so screens open in `0ms` without spamming the router.
- **Session management** (`SessionManager`) with single-shot auto-relogin and hard stops on wrong password, 5-attempt lockout, or 4-admin slot limit.

### Tech Stack
| Layer | Library / Technology |
|---|---|
| Language & UI | Kotlin 2.2, Jetpack Compose, Material 3 (Soft Pastel Bento) |
| Local Storage | Room DB (`v3`), DataStore Preferences, Android Keystore (AES-256-GCM) |
| Networking | OkHttp, `kotlinx.serialization` JSON |
| Background | WorkManager, AlarmManager, Foreground Service (optional Active Guard) |
| Utilities | ZXing Core (offline Wi-Fi QR codes) |
| Target SDK | `minSdk 26` (Android 8.0) · `targetSdk 36` · `compileSdk 37` |

### Documentation
- [ARCHITECTURE.md](docs/ARCHITECTURE.md) — System design, data flow & safety architecture
- [ROUTER_API_SPEC.md](docs/ROUTER_API_SPEC.md) — Reverse-engineered Tenda F6 HTTP/JSON API specification

### Project Structure
```text
tenda-f6-manager/
├── android-app/
│   ├── app/src/main/java/com/tendaf6/manager/
│   │   ├── automation/       # Alerts, alarms, WorkManager, Active Guard
│   │   ├── core/router/      # API client, serializers, queue, breaker, Wi-Fi guard, SWR repo
│   │   ├── data/             # Room DB, DataStore preferences, Keystore crypto
│   │   ├── engine/           # Channel optimizer, log diff, QR generator, config snapshots
│   │   └── ui/               # Soft Pastel Bento theme, components & dedicated screens
│   └── app/src/test/         # JUnit unit tests (serializers, wizard, breaker, engines)
└── docs/                     # API spec, architecture & screenshots
```

### Build From Source
```bash
git clone https://github.com/mh-mahim/tenda-f6-manager.git
cd tenda-f6-manager/android-app

# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build release APK (unsigned unless you add your own keystore.properties)
./gradlew assembleRelease
```

To sign your own release APK, create `android-app/keystore.properties` *(gitignored)*:
```properties
storeFile=release-keystore.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

### Contributing & Forking
Contributions, bug reports, and **multi-model router profiles** (F3, N301, AC6, etc.) are very welcome!
1. Fork the repository
2. Create a feature branch (`git checkout -b feat/your-feature`)
3. Run `./gradlew testDebugUnitTest` and confirm all tests pass
4. Open a Pull Request

---

## 🙌 Credits

- **Author:** [MD. MAHBUB HASAN MAHIM (@mh-mahim)](https://github.com/mh-mahim)
- **Made with [Antigravity](https://antigravity.dev)** — AI-assisted reverse engineering, architecture, UI design, and Kotlin/Compose development.
- *Disclaimer: This is an independent, unofficial open-source project and is not affiliated with or endorsed by Shenzhen Tenda Technology Co., Ltd.*

## 📄 License

Released under the [MIT License](LICENSE).
