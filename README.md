# view-d75 — TH-D75 settings for Android

[![CI](https://github.com/dennis-kf0rlx/view-d75/actions/workflows/ci.yml/badge.svg)](https://github.com/dennis-kf0rlx/view-d75/actions/workflows/ci.yml)
[![Security](https://github.com/dennis-kf0rlx/view-d75/actions/workflows/security.yml/badge.svg)](https://github.com/dennis-kf0rlx/view-d75/actions/workflows/security.yml)

![view-d75: the Android phone talks to the TH-D75 over Bluetooth](docs/images/hero.png)

A Kotlin / Jetpack Compose app that puts all **255 Kenwood TH-D75 settings** on the
phone and reads/writes them straight from the radio over **Bluetooth Classic SPP**
(the CAT/MCP `0M` / page protocol) — no PC or web bridge in the loop.

Version **0.1.3** · tested on a Moto Stylus 5G (2022) with a TH-D75 on firmware 1.03.

## What it does

<img align="left" width="320" src="docs/images/first-load.png" alt="view-d75 after first load">

- **Connects by itself at startup.** The title-bar button reads *Reading…* while
  connecting, turns into a **green `Read`** when the radio is connected (tap it to
  re-read all 255 settings) and becomes a **red `Connect`** with an on-screen error
  if the radio is not reachable.
- Eight sections: Favorites, APRS, D-STAR/DV, GPS, Radio Basics, Audio, Display,
  Connections. Every section/sub-row starts **collapsed**; a fixed
  `Collapse all / Expand all` bar sits under the search field.
- Search as you type — a few letters (e.g. `back`) or a menu number fill the list
  below.
- Large, bright green-on-plum "synthwave sunset" theme with the whole UI font
  scaled up for easy reading.
- A detail sheet for every setting: current value read from the radio, the right
  control (select / toggle / number / text) with validation, and **Re-read from
  radio / Revert / Apply & verify pinned at the top** so they can never scroll out
  of view.
- Tap the green **ⓘ** beside a setting's name for a small card with the manual's
  **what it does** and **how to set it** text — bundled offline with the app.
- Gear → **Layout & profiles** opens **Import profile…** (a `.json` or `.csv` sent by
  email/link, with a preview and Stage step before the normal Apply & verify) and
  **Export settings…** (all 255 current values to a file you choose). No new
  permissions, no network. Changes are **staged** until `Apply & verify`; the app writes only the
  changed pages, reads them back, and reports `Verify passed — N written & read
  back OK (Bluetooth)`.
- Favorites, section order/hide and collapse state stay on the phone. Nothing is
  logged or sent anywhere — the app has no Internet permission.
- No settings are flagged high-risk. Turning **Bluetooth off over a Bluetooth
  connection is refused** (the link would drop) — change it on the radio or over USB.
- **About** shows version, catalog, live connection, how writes work, privacy, the
  manual location and credits/licence.

The picture shows the app after it first loads — connected over Bluetooth (green
**Read**), every section folded.

<br clear="left">

## Screens

| Help card (ⓘ) | Import profile |
|---|---|
| <img src="docs/images/help-card.png" width="300" alt="Setting help card"> | <img src="docs/images/profile-import-preview.png" width="300" alt="Import profile preview"> |
| Tap the green ⓘ for the manual's what-it-does / how-to-set-it text. | Preview a JSON/CSV profile: what changes, what matches, what is skipped. |

| Layout & profiles (gear) | Export warning |
|---|---|
| <img src="docs/images/layout-profiles.png" width="300" alt="Layout and profiles sheet"> | <img src="docs/images/export-warning.png" width="300" alt="Export warning"> |
| Import profile… / Export settings… sit at the top of the gear sheet. | Export writes all 255 current values after a personal-data warning. |

## Install

You need an Android phone (8.0 or newer) with Bluetooth and a Kenwood TH-D75.
There is no store listing, so the APK is downloaded and installed by hand:

1. On the phone, open the Releases page and download `app-release.apk`:
   https://github.com/dennis-kf0rlx/view-d75/releases/latest
2. Tap the downloaded file. Android will ask whether that app (the browser or file
   manager) may install apps — allow it, then tap **Install**.
3. Open **TH-D75 Settings**. When it asks to let the app use Bluetooth (Nearby
   devices), tap **Allow**.

That's it. The app looks for the paired radio as soon as it opens.

## Pair the radio (once per phone)

1. Phone: **Settings → Bluetooth → on → Pair new device**.
2. TH-D75: **Menu No. 934 (Pairing Mode)** → press **[A/B]** (OK). A 60-second
   countdown starts.
3. Phone: tap **TH-D75** under *Available devices*.
4. A passkey appears on both screens — press **[A/B]** (OK) on the radio first,
   then **Pair** on the phone.
5. Radio shows **Pairing is completed** — press **[A/B]** (OK).

Then just open the app; it finds the paired `TH-D75` and connects.

## Build it yourself

For developers: JDK 17 and the Android SDK (platform 35, build-tools 35).

```bash
export ANDROID_HOME=$HOME/Android/Sdk JAVA_HOME=/usr/lib/jvm/java-17-openjdk
./gradlew assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

## Checks

Every push and pull request runs on GitHub Actions:

- **CI** — Gradle wrapper validation, unit tests, Android lint, debug and release builds,
  APK signature check, and a permission gate that fails if anything other than the
  Bluetooth permissions is declared.
- **Security** — Gitleaks secret scan, MobSF static scan (uploaded to the Security tab),
  Quark malware-behaviour score of the debug APK (fails on High Risk), and an optional
  VirusTotal scan when a `VIRUSTOTAL_API_KEY` repository secret is set.
- **Dependabot** alerts and security updates; weekly grouped patch/minor update pull
  requests for Gradle and GitHub Actions (major versions are ignored).

## Documentation

- **[docs/VIEW-D75-USER-MANUAL.pdf](docs/VIEW-D75-USER-MANUAL.pdf)** — the full
  manual (257 pages): install, pairing and a 4-page *how to use* preface with
  screenshots (including the Profiles import/export steps), then one page per setting
  (253 settings) with what it does, what to enter, clickable references, and both its
  detail sheet and its help card (ⓘ) screenshots.
- [docs/USER-MANUAL.md](docs/USER-MANUAL.md) — the short text version.
- [LICENSE](LICENSE) — MIT.
- [docs/PLAN-profile-import.md](docs/PLAN-profile-import.md) — implemented in 0.1.3:
  profile import/export format, validation rules and design notes.

Reference copies of the Kenwood manuals used for the setting descriptions live in
`docs/refs/` **outside git** (JVCKENWOOD copyright — do not redistribute).

## Layout

```text
app/src/main/java/org/dsh/d75settings/
  domain/     catalog model, taxonomy/order, validation, formatting
  transport/  RadioTransport, BtSppTransport, PageImage,
              RadioRead, RadioWrite
  ui/         SettingsViewModel, SettingsScreen, DetailSheet, Dialogs, theme
  data/       DataStore-backed preferences (favorites, order, collapse)
docs/         user manual PDF/HTML, screenshots, reference index
```

## Credits

Written by DSH models: DeepSeek v4.1-Flash and local Qwen4-35B-A3B (c3).
Created, directed and supervised by Dennis Hill (KF0RLX). Human review and
testing by Dennis Hill (KF0RLX).

MIT License — provided as-is, without warranty of any kind. Use at your own risk.
KENWOOD and TH-D75 are trademarks of JVCKENWOOD Corporation; this is an
independent project, not affiliated with or endorsed by them.
