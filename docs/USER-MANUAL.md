# view-d75 — user manual (TH-D75 settings on Android)

How to browse, change and verify the TH-D75's 255 settings from the phone. Screenshots are from a Moto Stylus (2022) connected to a TH-D75 over Bluetooth Classic SPP.

---

## 1. Before you start

1. On the radio: **Menu 930 = Bluetooth On**; pair once via **Menu 934 (Pairing Mode)** from Android Bluetooth settings.
2. Install the APK and grant the Bluetooth permission:
   `adb install -r app-debug.apk` · `adb shell pm grant org.dsh.d75settings android.permission.BLUETOOTH_CONNECT`
3. Tap **Read** — the app enters MCP settings mode, reads all pages, and exits. Status turns **"Radio: connected (Bluetooth SPP) · 255 settings"**.

![Launch](01-launch.png)  ![Connected](02-connected.png)

---

## 2. Finding a setting

Tap the search field and type a label, a keyword, or a **menu number** (e.g. `510`). Results are grouped under a "Search results — N of 255" header.

![Search](03-search.png)

---

## 3. Changing a select value

Tap the row (e.g. *Backlight Control*, menu 900). The detail sheet shows the breadcrumb, menu number, current value and the options; the current value is ticked.

![Select sheet](04-select-sheet.png)

Pick a different option (it highlights immediately) — nothing is written yet.

![Chosen](05-select-chosen.png)

Close the sheet: the row shows a **cyan dot** (staged) and the bottom bar appears with **"1 change staged"**, **Discard** and **Apply & verify**.

![Staged](06-staged-applybar.png)

Tap **Apply & verify** — the app writes only the changed pages, reads them back, and reports:

![Verify](07-verify.png)

---

## 4. Toggles

Toggle rows (e.g. *Beep*) open a switch. Tap the switch to stage the new state; the label flips On/Off.

![Toggle sheet](08-toggle-sheet.png)  ![Toggle changed](09-toggle-changed.png)

---

## 5. Text fields

Text settings (e.g. *Power On Message*) show the current string and an editable field with the catalog's byte-length limit; the keyboard opens under the field.

![Text sheet](10-text-sheet.png)  ![Text edited](11-text-edited.png)

---

## 6. High-risk settings

13 settings are marked high-risk (TX inhibit, interface routing, Bluetooth on/off…). Applying any batch that contains one opens a consolidated confirmation listing every affected setting and old → new. **Cancel** keeps the changes staged and writes nothing.

![High-risk confirm](12-highrisk-dialog.png)

---

## 7. Safety guard — Bluetooth on/off

Turning Bluetooth **off** while the session runs over Bluetooth is refused before any write:

![Guard](13-guard.png)

Use USB for that change, or keep Bluetooth on. The guard also blocks the same move from the apply bar when other changes are staged.

---

## 8. Section order

The gear icon opens the order panel: move sections up/down, show/hide. Favorites stays pinned on top. Order persists in app storage.

![Order panel](14-order.png)

---

## 9. About

Version, catalog schema/date, setting count and high-risk count.

![About](15-about.png)

---

## 10. Favorites

Star any row to pin it to the Favorites section; the star toggles and the pin survives restarts.

![Favorite](16-favorite.png)

---

## 11. How settings are written (safety model)

- Edits are **staged only**; nothing changes until **Apply & verify**.
- Only **changed pages** are written; the affected pages are re-read and every changed field compared.
- Failures keep the change staged and mark it unverified; nothing is silently retried.
- The MCP session is released after each operation; a wedged session is recovered by power-cycling the radio (never by retry loops).

## 12. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| "Bluetooth read failed: bt socket closed" | Radio already connected to another host (e.g. the Linux box) or out of range; disconnect the other host and retry. |
| "TH-D75 is not paired" | Pair the radio again (Menu 930 on, Menu 934 pairing mode). |
| Apply says *Refusing: turning Bluetooth off…* | Expected guard; use USB for that setting. |
| Values differ from the radio's menu | Tap **Read** again; the app never caches across sessions. |

---

*Screenshots: `docs/manual/01-launch.png` … `16-favorite.png`. This manual is also the step record for the exhaustive 253-setting test in `FULLTEST/`.*
