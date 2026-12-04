# Taeb (تائب) — Android Adult-Content & Ad Blocker

**Download Website:** https://sam191139.github.io/Taeb/

System-wide Android adult-content and ad blocker with on-device DNS filtering, SafeSearch enforcement, accountability-partner PIN lock, and optional Device Owner Strict Mode.

---

## New User Guide: How Taeb Works & What to Do

### How Taeb Protects Your Phone
1. **On-Device DNS Filter**: Blocks 40,000+ adult domains and 50,000+ ad/tracker domains system-wide (with a **Block App Ads** toggle on the Home screen), and enforces **SafeSearch / Restricted Mode** on Google, Bing, and YouTube.
2. **Tamper & Uninstall Protection**: Keeps protection active continuously and prevents disabling or removing Taeb without authorization.
3. **Partner PIN Gate**: Once setup is finished, opening Taeb itself requires your accountability partner's **6-digit PIN** (which unlocks a **10-minute** partner session).

### Step-by-Step Setup (First Time)
1. **Install the APK** (`app-debug.apk`) on your phone and open **Taeb**.
2. **Have a trusted friend (accountability partner) with you** before you reach Step 6.
3. Follow the 7-step Setup Wizard in order:
   - **Step 1**: Read how Taeb works and check the consent box.
   - **Step 2**: Grant **VPN permission** so DNS filtering starts.
   - **Step 3**: Activate **Device Admin** protection.
   - **Step 4**: Enable **Taeb Protection** in Accessibility settings *(on Android 13+, tap **Open App Info → ⋮ → Allow restricted settings** first)*.
   - **Step 5**: Disable **Battery Optimization** (and on Xiaomi/Oppo/Samsung, enable **Autostart** / **Unrestricted** battery).
   - **Step 6 (Hand phone to your friend)**: Your friend enters a secret **6-digit PIN** twice and chooses the Strict Mode exit cooldown (0–72h). **Do not share this PIN with the phone owner.**
   - **Step 7**: Tap **Finish & Protect** (or follow Strict Mode instructions if provisioning Device Owner).

### Everyday Use & Partner Controls
- **Open Taeb**: Prompts for the 6-digit Partner PIN. Entering it unlocks a **10-minute partner session**.
- **During the 10-minute session**: Your partner can pause protection (`Turn off protection`), re-enable it (`Resume protection now`), toggle **Block App Ads**, change the PIN (`Partner: Change PIN`), or tap **Lock Taeb now** when handing the phone back.
- **Uninstalling (Normal Mode)**: Partner unlocks the 10-minute session → **Settings → Security → Device admin apps → Deactivate Taeb** → uninstall Taeb.

---

## Build Instructions

1. Open this folder in **Android Studio** (or run Gradle CLI with JDK 17/21).
2. *(Optional)* Refresh the local adult and ad domain blocklists:
   ```bash
   python3 tools/update_blocklist.py
   ```
3. Build the APK:
   ```bash
   ./gradlew assembleDebug
   # or for release:
   ./gradlew assembleRelease
   ```
4. Run unit tests:
   ```bash
   ./gradlew testDebugUnitTest
   ```

## Strict Mode (Device Owner) Provisioning

Strict Mode adds OS-level Device Owner enforcement on top of Normal Mode.

1. Factory reset the device (or remove all Google/work accounts).
2. Install the Taeb APK via `adb install -r app/build/outputs/apk/release/app-release.apk`.
3. Provision Device Owner:
   ```bash
   adb shell dpm set-device-owner app.taeb.blocker/com.example.guard.guard.AdminReceiver
   ```
4. Complete the in-app Setup Wizard and hand the phone to your accountability partner to set the 6-digit PIN and exit cooldown.

### Emergency Exit Path
In Strict Mode, the partner can tap **Strict Mode Emergency Exit** on the Home screen. Entering the PIN starts the configured cooldown (0–72h); entering the PIN again after the cooldown clears Device Owner restrictions.

## OEM Background Keep-Alive Notes
- **Xiaomi (MIUI/HyperOS):** Settings → Apps → Taeb → enable **Autostart**, set Battery Saver to **No restrictions**.
- **Oppo/Realme (ColorOS):** App Info → Battery usage → enable **Allow foreground activity** and **Allow auto launch**.
- **Samsung (One UI):** Battery → Unrestricted; remove Taeb from Sleeping/Deep Sleeping apps.
