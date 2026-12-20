# QueueSend — Android Auto-Messenger (Kotlin + Jetpack Compose)

**QueueSend** is a 100% offline personal Android automation app built with **Kotlin**, **Jetpack Compose (Material 3)**, **`AccessibilityService`**, and a draggable **Floating Overlay Controller**. It lets you automatically send a single message repeatedly or cycle through a serial queue of 2–4+ messages across messaging apps.

---

## Download Installable APK

> **[Download QueueSend v1.0.0 APK (Signed Release)](https://github.com/imsabbiir/queuesend-android/releases/latest/download/QueueSend-v1.0.0.apk)**
>
> All releases: [GitHub Releases](https://github.com/imsabbiir/queuesend-android/releases/latest)

- **Minimum Android Version:** Android 8.0 (API 26) — compiled & targeted against Android 15 (API 35)
- **Privacy Guarantee:** Zero `INTERNET` permission in `AndroidManifest.xml` — 100% offline on-device execution

---

## Key Features

- **Single-Message Repeat:** Send one message repeatedly (`A → A → A ...`).
- **Serial Message Queues (2–4+ Messages):**
  - **Full Sequence (`FULL_SEQUENCE`):** `A → B → C → A → B → C ...`
  - **Per-Message Repeat (`PER_MESSAGE`):** `A → A → B → B → C → C ...`
- **Full Unicode, Bengali & Emoji Support:** Safe handling of Bengali conjuncts (`যুক্তবর্ণ`), Banglish, English, emojis, and multi-line text with `ACTION_SET_TEXT` + automatic `Clipboard / ACTION_PASTE` fallback.
- **Multi-App Support + Manual Crosshair Target Picker:**
  - Built-in profiles for **WhatsApp**, **WhatsApp Business**, **Messenger**, **Telegram**, **Instagram DM**, **Google Messages**, **Samsung Messages**, plus generic fallback.
  - Built-in **2-Step Crosshair Target Picker** (with *"Type in Chat"* pass-through mode) so you can calibrate input & send buttons manually if any app changes its UI.
- **In-App "Test Chat" Sandbox:** Offline mock chat inside QueueSend (with a *Mimic hidden Send icon* toggle) so you can safely test single/serial queues, timing, and Bengali text with **0% ban risk**.
- **Safety & Anti-Ban Guardrails:**
  - Configurable delay floor (default `1.5s` external / `0.5s` sandbox) + **±25% human-like random jitter** (ON by default) + optional breather cooldown.
  - Caution warning (`>30`), high-volume confirmation (`>50`), hard session cap (`200`), and SMS 70-char Bengali/Unicode billing warning.
  - **5-Layer Instant Emergency Stop:** Prominent floating Red **STOP** button, hardware **Volume-Down** key, persistent notification **STOP**, automatic pause on **Screen-Off**, and automatic pause on **App Switch / Chat Change**.

---

## Installation Guide (Android 8 – 15)

### 1. Install the APK
1. Download **`QueueSend-v1.0.0.apk`** from [Releases](https://github.com/imsabbiir/queuesend-android/releases/latest).
2. Open the APK from your phone's **Files** app and allow **"Install unknown apps"** when prompted.
   - *Samsung OneUI 6+:* If blocked, temporarily disable **Settings → Security and privacy → Auto Blocker**.
   - *Google Play Protect:* Tap **More details → Install anyway** if prompted for an unrecognized personal developer certificate.

### 2. First-Time Permissions (Android 13 / 14 / 15 Sideloaded Apps)
QueueSend includes an in-app **5-Step Setup Wizard** that guides you through every permission:
1. **Allow Restricted Settings (Android 13+):** Open **App Info → top-right `⋮` menu** *(or scroll to the bottom on Android 15 / Xiaomi HyperOS)* → **Allow restricted settings** → confirm PIN/biometric.
   *(Tip: If the `⋮` menu isn't visible yet on Android 14+, tap the greyed-out QueueSend entry in Accessibility Settings once first, then return to App Info.)*
2. **Accessibility Service:** Enable **QueueSend Auto-Messenger**.
3. **Draw Over Other Apps:** Allow floating control pill.
4. **Notifications (Android 13+):** Allow foreground status & quick Stop notification.
5. **Battery Unrestricted (Recommended):** Prevents Xiaomi/Samsung/Realme/Vivo from pausing the service mid-run (OEM-specific instructions are available inside **Settings → OEM Guide**).

---

## Responsible Use Disclaimer

Automated or rapid messaging may violate third-party Terms of Service (WhatsApp, Messenger, Instagram, Telegram) and can lead to temporary or permanent account restrictions. Always use sensible delays (`≥ 2s` with random jitter ON), test inside the in-app **Test Chat Sandbox** first, and only message recipients with consent.

---

## Building From Source

### Requirements
- **JDK 17 or JDK 21** (`JAVA_HOME` configured)
- **Android SDK** (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`) with `ANDROID_HOME` set (or `sdk.dir=...` in `local.properties`)

### Build Commands (Windows PowerShell)
```powershell
# Run JVM unit tests
.\gradlew.bat testDebugUnitTest

# Build Debug APK
.\gradlew.bat assembleDebug

# Build Release APK (add keystore.properties to sign release builds)
.\gradlew.bat assembleRelease
```

### Architecture Overview
- **UI:** Jetpack Compose (Material 3), Type-safe Navigation Compose, Dynamic Color (Android 12+)
- **DI & Persistence:** Hilt (KSP), Room DB (Presets, Ordered Messages, Calibrations, Run Logs), Preferences DataStore
- **Automation Engine:** `QueueSendAccessibilityService` (4-tier node discovery + `dispatchGesture` fallback), `AutomationOrchestrator` (Mutex-guarded 6-state machine), `AutomationForegroundService` (`specialUse` FGS compliant with Android 14/15), and Compose-hosted `OverlayWindowManager`
