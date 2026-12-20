# Tenda F6 Router API Specification (Reverse-Engineered & Verified)

- **Tested Device:** Tenda F6 (`V12.02.01.73_multi`)
- **Web Stack:** Embedded GoAhead/eCos HTTP server (`http://<router-ip>`)
- **Official App Flag:** `CONFIG_TENDA_APP="n"` (unsupported by official Tenda WiFi app)

## 1. Authentication & Session Behavior
- **Login:** `POST /login/Auth`
  - Form field: `password=<Base64(UTF8(password))>`
  - Success: Redirects to `/index.html`, sets cookie `ecos_pw`.
  - Error codes on redirect query (`/login.html?<code>`):
    - `1`: Password error
    - `2` / `3`: Max **4 administrators** logged in simultaneously
    - `10..14`: Wrong password attempts remaining (`14` = 4 left ... `10` = 5 failed attempts -> **3-minute lockout**)
- **Logout:** `POST /goform/loginOut` with `action=loginout` -> `{"errCode":"0"}`
- **Session Expiry Detection:** Unauthenticated `GET /goform/*` redirects to `/login.html` (`<!DOCTYPE html>...`) or returns `{}`.
- **Concurrency & Rate Limit Findings:**
  - Rapid parallel requests cause socket timeouts on the embedded HTTP server.
  - Sequential requests with `Connection: close` and `>= 350ms` spacing return 100% reliably.

## 2. Verified Endpoints & Modules

### Home / Capabilities
- `GET /goform/getHomePageInfo?random=<r>&modules=loginAuth,wifiRelay,hasNewSoftVersion`

### Post-Factory-Reset Quick Setup Wizard (Verified on Real Reset Hardware)
- **Detection:** Factory-reset router (`restore_quick_set=1`) redirects `/` to `/quickset.html` (loads `/js/quickset.js`), and `GET /goform/getWizard` returns live JSON (whereas configured routers return empty body `0 bytes`).
- `GET /goform/getWizard?random=<r>&modules=lanCfg,wanDetection,wanBasicCfg,isWifiClients,wifiBasicCfg`
  - `wanDetection.wanDetection`: `detecting` | `disabled` | `pppoe` | `dhcp` | `static`
- `POST /goform/setWizard`
  - `module1=wifiBasicCfg` (`wifiSSID`, `wifiPwd`, `wifiNoPwd=true` when empty)
  - `module2=wanBasicCfg` (`wanType`, PPPoE or Static IP fields)
  - `module3=synSysTime` (`sysTimeZone` as numeric UTC hour offset, e.g. Dhaka = `6`, **not** index `51`)
  - Response: `{"errCode":"0"}`

### Status & Live Telemetry
- `GET /goform/getStatus?random=<r>&modules=internetStatus,deviceStatistics,systemInfo,wanAdvCfg,wifiRelay,wifiBasicCfg,sysTime`
  - **Note:** Response JSON key is spelled `deviceStastics` (router typo) and gateway key is `statusWanGaterway`.
  - `wanConnectStatus` encodes connection state (`0106`, `0206`, `0306` = connected; `0307` = PPPoE auth failure; etc.).

### Connected Devices, Naming, Block/Unblock & Bandwidth Control
- `GET /goform/getQos?random=<r>&modules=localhost,onlineList,macFilter`
  - **Note:** Response key for uptime is `qoslistConnetTime`.
  - Speed limit `>= 38401` (router uses `38528`) means **No Limit**.
- `POST /goform/setQos` (Verified `{"errCode":"0"}`)
  - `module1=onlineList&onlineList=<rows>` (`\t`-separated: `hostname\tremark\tmac\tupLimit\tdownLimit\taccess`, `\n`-joined)
  - `module2=macFilter&macFilterList=<rows>` (omitted when `curFilterMode == "pass"`)
  - **Firmware Hard Limits:** Max **10** blacklisted devices, max **20** speed-limited devices.

### Wireless Settings
- `GET /goform/getWifi?random=<r>&modules=wifiEn,wifiBasicCfg,wifiAdvCfg,wifiPower,wifiTime,wifiWPS,multiSSID`
- `POST /goform/setWifi` (`wifiEn`, `wifiBasicCfg`, `multiSSID`, `wifiTime`, `wifiAdvCfg`, `wifiWPS`, optional `wifiPower`)
- `POST /goform/setWifiWps` (`action=pbc`)

### Internet & Operating Mode
- `GET /goform/getWAN?random=<r>&modules=wifiEn,wifiRelay,lanCfg,wanBasicCfg,wanAdvCfg,internetStatus`
- `GET /goform/getWifiRelay?random=<r>&modules=wifiScan` (on-demand upstream Wi-Fi scan)
- `POST /goform/setWAN` / `POST /goform/setWifiRelay` (supports `disabled` Router, `wisp`, `client+ap` Universal Repeater, `ap` AP; WAN types `pppoe`, `dhcp`, `static`)
- `POST /goform/setMacClone` (`module1=wanAdvCfg&macClone=clone&wanMAC=<macHost>`)

### Parental Controls (Backend Supported)
- `GET /goform/getParentControl?random=<r>&modules=parentCtrlList,parentAccessCtrl`
- `POST /goform/setParentControl` (`parentCtrlList` max 10 devices, `parentAccessCtrl` schedule + URL filter up to 32 rules)

### Advanced (NAT, Firewall & Filtering)
- `GET /goform/getNAT?random=<r>&modules=staticIPList,portList,ddns,dmz,ping,upnp,lanCfg,macFilter,localhost,wifiRelay,onlineList,apIsolation`
- `POST /goform/setNAT`:
  - `staticIPList` (IP-MAC Binding, max 20)
  - `portList` (Port Forwarding, max 16, `inIP;inPort;outPort;protocol` `~`-joined)
  - `dmz`, `ddns` (`oray.com`, `no-ip.com`, `dyn.com`), `upnp`, `macFilter` (`deny` max 10 / `pass` max 20), `ping`, `apIsolation`

### Administration & Maintenance
- `GET /goform/getSysTools?random=<r>&modules=loginAuth,wanAdvCfg,lanCfg,softWare,wifiRelay,sysTime,remoteWeb,isWifiClients,systemInfo,hasNewSoftVersion`
- `POST /goform/setSysTools` (Password change Base64, `wanAdvCfg` MTU/MAC/port speed, `lanCfg` IP/DHCP/DNS, `remoteWeb`, `sysTime` timezone, `softWare.autoMaintenanceEn`)
- `POST /goform/sysReboot` (`module1=sysOperate&action=reboot`) -> `{"errCode":"100"}`
- `POST /goform/sysRestore` (`module1=sysOperate&action=restore`) -> `{"errCode":"100"}`
- `GET /cgi-bin/DownloadSyslog/RouterSystem.log`
- `GET /cgi-bin/DownloadCfg/RouterCfm.cfg`
- `POST /cgi-bin/UploadCfg` (multipart `inportFile`)
- `POST /cgi-bin/upgrade` (multipart `upgradeFile`)
