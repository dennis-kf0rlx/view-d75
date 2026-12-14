# view-d75 — TH-D75 settings for Android

Native Android app (Kotlin + Jetpack Compose) that displays all **255 TH-D75 settings**
in a phone-first UI and reads/writes them over **Bluetooth Classic SPP** (CAT/MCP
`0M`/page protocol) — no PC bridge needed.

Status: **M1–M4 working and verified on a Moto Stylus (2022) + TH-D75 (fw 1.03)**:
mock UI, HTTP-bridge read/write (settings-ui on the LAN), and direct Bluetooth SPP
read/write with read-back verification.

## Features

- Eight usage-ordered sections over the full catalog: Favorites, APRS, D-STAR/DV,
  GPS, Radio basics, Audio, Display, Connections.
- Search (label / keywords / menu number), favorites, collapsible sections and
  sub-groups; dark Material 3 theme, ≥48 dp touch targets.
- Detail sheet with the right control per type (select / toggle / number / text
  with validation), staged changes, sticky Apply bar.
- No settings are flagged high-risk (confirm-dialog path remains); a hard guard refuses
  `radio.BluetoothOnOff=false` over a Bluetooth session.
- Read-back verification after every write; changed pages only.
- Transports: MOCK (offline), HTTP bridge (settings-ui on a LAN host), Bluetooth
  SPP (RFCOMM channel 2, same MCP stream as USB).

## Build

Requires JDK 17 and the Android SDK (platform 35, build-tools 35).

```bash
export ANDROID_HOME=$HOME/Android/Sdk JAVA_HOME=/usr/lib/jvm/java-17-openjdk
./gradlew test
./gradlew assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

Install on a tethered phone with USB debugging:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant org.dsh.d75settings android.permission.BLUETOOTH_CONNECT
```

## Bluetooth

Pair the radio to the phone once: on the TH-D75, **Menu 930** (Bluetooth On) →
**Menu 934** (Pairing Mode); pair from Android Bluetooth settings. The app connects
to the bonded device named `TH-D75` on SPP and enters MCP mode for each operation.

## Layout

```text
app/src/main/java/org/dsh/d75settings/
  domain/     catalog model, taxonomy/order, validation, formatting
  transport/  RadioTransport seam, MockRadio, BtSppTransport, PageImage,
              RadioRead (BT read), RadioWrite (BT write+verify), HttpBridge
  ui/         SettingsViewModel, SettingsScreen, DetailSheet, Dialogs, theme
  data/       DataStore-backed preferences (favorites, order, collapse state)
```

Planning and design notes: `../../PLAN-D75-ANDROID.md` and the approved clickable
prototype `../../d75-ui-emulator.html`.
