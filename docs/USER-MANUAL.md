# view-d75 — short user guide

TH-D75 settings on Android. Version 0.1.3. Screenshots: Moto Stylus 5G (2022),
TH-D75 firmware 1.03 over Bluetooth SPP, 2026-12-14.

The full manual — install, pairing, using the app, and one page per setting with
description, input help, references and a screenshot — is
[VIEW-D75-USER-MANUAL.pdf](VIEW-D75-USER-MANUAL.pdf) (257 pages, 253 settings).

## 1. Install and pair

1. Download the APK from the **Releases** page
   (https://github.com/dennis-kf0rlx/view-d75/releases/latest), allow *install
   unknown apps* for the browser/file manager, open **TH-D75 Settings**, and allow
   **Nearby devices** (Bluetooth).
2. Phone: **Settings → Bluetooth → on → Pair new device**.
3. TH-D75: **Menu No. 934 (Pairing Mode)** → **[A/B]** (OK); a 60-second countdown
   starts. Tap **TH-D75** on the phone when it appears.
4. A passkey shows on both screens: press **[A/B]** (OK) on the radio first, then
   **Pair** on the phone.
5. When the radio shows **Pairing is completed**, press **[A/B]** (OK).

Pairing is done once per phone. To re-pair, forget the device on the phone and
repeat from step 2.

## 2. Starting up

Open the app. It looks for the paired TH-D75 over Bluetooth straight away — no tap
needed. While connecting the button reads **Reading…**; when the radio is connected
it becomes a **green `Read`**; if it cannot connect it becomes a **red `Connect`**
and a red message appears at the top (for example `Bluetooth read failed:
Bluetooth is off`). Fix Bluetooth or range, then tap **Connect**. Tapping the green
**Read** re-reads all 255 settings.

<img src="manual/items/preface-main.png" width="300" alt="Connected">

## 3. Finding a setting

The list opens with every section and sub-row **collapsed**. Tap a section heading
to open it, or use **Collapse all / Expand all** under the search box.

Type the start of a word — `back` finds Background Color, Backlight Control and
Backlight Timer — and the results fill in below as you type. A menu number works
too (`906`). Clear the search with the ×.

## 4. Changing a setting

Tap a row to open its sheet. **Current (read from radio)** is what the radio has
now. Pick or type a new value: it is only **staged** (Staged line; cyan dot on the
row) — nothing is written yet. **Re-read from radio**, **Revert** and **Apply &
verify** are pinned at the top of the sheet and never scroll out of view.

Tap **Apply & verify**: only the changed pages are written, read back and checked;
the app reports `Verify passed — 1 written & read back OK (Bluetooth)` and releases
the radio. **Revert** drops the staged value. A mismatch keeps the change staged.

Tap the green **ⓘ** beside the setting name for a small card with the manual's
**WHAT IT DOES** and **HOW TO SET IT** text. It is read-only and works offline;
Close, Back or a tap outside returns to the sheet with any staged value untouched.

<img src="manual/items/preface-sheet.png" width="300" alt="Staged change">

## 5. Profile import / export

The gear button opens **Layout & profiles**, with two rows above the section list:

- **Import profile…** picks a `.json` or `.csv` profile file (for example one saved from
  an email or download). Nothing is written yet: the preview shows
  `N to stage · M already matching · K skipped` and each row's current → new value or
  its error. **Stage N changes** puts the valid rows into the normal staged list; then
  use **Apply & verify** as usual. **Cancel** leaves everything untouched.
- **Export settings…** writes all 255 current values to a JSON file you choose, after a
  short warning that it contains callsigns and positions.

Importing needs no PC, no file permission and no network. A JSON file whose top level
has `settings` (or a plain `{id: value}` map, the web console backup shape, or a list
of `{"id","value"}`) is accepted; CSV is `id,value` with one setting per row (quoted
values can contain commas). Unknown ids, duplicates, wrong types and out-of-range
values are listed as skipped rows.

## 6. Sections, favorites, About

- Star on a row = Favorite (Favorites sits on top).
- Gear in the title bar = Section order: reorder, show/hide; Favorites always first.
- **About**: version, catalog, connection type, how writes work, privacy, manual
  location, credits and the MIT licence notice.

<img src="manual/items/preface-connect.png" width="300" alt="No radio">

## 6. Safety and troubleshooting

- Changes are staged; nothing is written until **Apply & verify**. Only changed
  pages are written and read back; failures keep the change staged.
- Turning **Bluetooth off over a Bluetooth connection is refused** — it would drop
  the link. Change it on the radio or over USB.
- `Bluetooth read failed: Bluetooth is off` — turn phone Bluetooth on, tap **Connect**.
- `Bluetooth read failed: …` after a radio or phone restart — the bond may be stale:
  forget `TH-D75` on the phone, pair again via Menu 934.
- Values look like catalog defaults rather than the radio's — the app is not
  connected (red **Connect**); fix the link and tap **Connect**.
- Shortcuts: `Collapse all / Expand all`; search by label, keyword or menu number.

## 7. Where things are

- App: Kotlin + Jetpack Compose; Bluetooth Classic SPP (RFCOMM ch. 2), CAT/MCP page
  protocol; no PC bridge required.
- Favorites, section order and collapse state are stored on the phone only; no
  logging or analytics.
- Source and build instructions: repository [README](../README.md).
