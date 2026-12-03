# Guard — Testing & Verification

## Unit Tests (`./gradlew testDebugUnitTest`)

| Test Suite | Cases | Status | Coverage |
|---|---|---|---|
| `BlocklistTest` | 2 | Passed | Exact domain, subdomain, trailing-dot, case-insensitive, and critical DoH bypass list matching |
| `DnsPacketTest` | 2 | Passed | IPv4/UDP DNS query parsing, NXDOMAIN response + IPv4 header checksum, SafeSearch A-record & AAAA NODATA responses |
| `PinManagerTest` | 2 | Passed | PBKDF2-HMAC-SHA256 (210k iterations) determinism/salt isolation, exponential lockout escalation & 24h cap |

## Manual Device Checklist

### 1. Setup & Always-On
- [ ] Complete 7-step Setup Wizard (consent, VPN permission, Device Admin, Accessibility + Android 13+ Restricted Settings, Battery Optimization, Partner 6-digit PIN).
- [ ] Reboot device and confirm `BootReceiver` restarts `DnsVpnService`.
- [ ] Verify `WatchdogWorker` restores protection if the service is stopped.

### 2. Filtering & SafeSearch
- [ ] Verify adult domains from `assets/blocklist.txt` fail to resolve (NXDOMAIN) in Chrome, Firefox, and in-app WebViews.
- [ ] Verify DoH endpoints (`dns.google`, `cloudflare-dns.com`, etc.) are blocked so browser Secure DNS falls back or fails.
- [ ] Verify Google, Bing, and YouTube enforce SafeSearch / Restricted Mode.

### 3. Tamper & Bypass Resistance
- [ ] Open Settings → Apps → Guard (App Info), Uninstall dialog, VPN settings, Private DNS, Device Admin, and Accessibility service page → verify `PinActivity` blocks access.
- [ ] Verify wrong PIN triggers shake + lockout after 5 failures (15 min base, doubling up to 24h).
- [ ] Verify correct PIN grants a 10-minute window and "Turn off protection" auto-resumes after 10 minutes.
- [ ] Enable Private DNS (`dns.google`) or another VPN → verify `HomeScreen` displays the full-screen red **NOT PROTECTED** state.

### 4. Strict Mode (Device Owner)
- [ ] Provision on a factory-reset device with no accounts:
  `adb shell dpm set-device-owner com.example.guard/.guard.AdminReceiver`
- [ ] Verify uninstall block, always-on VPN lockdown, Safe Mode block, Factory Reset block, and suspension of installed bypass apps (`assets/bypass_apps.txt`).
- [ ] Verify Emergency Exit path works after Partner PIN + configured cooldown (0–72h).
