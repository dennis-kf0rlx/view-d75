# Profile import / export — proposed, not built

**Status: idea only (2026-12-14).** The app cannot import or export files today.
This is written down so it is ready if anyone asks for it.

## The idea

A TH-D75 owner prepares a setup — GPS and its NMEA sentences, the TNC speed and
band, APRS beacon settings, whatever — and sends it to someone else as a file
(email attachment, chat, or a link to download). The other person saves the file,
opens it in view-d75, sees a preview of what would change, and applies it.

No PC, no server, no Internet permission in the app. Just a file the user already
has.

## Format

**JSON** is the canonical format:

```json
{
  "format": "thd75-profile",
  "version": 1,
  "description": "Portable GPS + TNC setup",
  "settings": {
    "aprs.MyCallsign": "KF0RLX",
    "aprs.TncDataSpeed": 2,
    "aprs.TncDataBand": 0,
    "gps.BatterySaver": true,
    "gps.OperationMode": "Normal"
  }
}
```

- Keys are setting **ids** from `catalog.json` (`aprs.TncDataSpeed`), not menu
  numbers: menu numbers repeat (591, 551, 406, 203, …), so a menu number is only
  accepted when it is unambiguous.
- Values are the normal JSON types — booleans, numbers, strings. Select and
  toggle values may also be written as the option label (`"On"`, `"Normal"`)
  instead of the raw value; the existing validator decides what is valid.
- `format` / `version` / `description` are optional metadata. A plain list form
  `[{"id": "...", "value": ...}]` and the web console's backup shape
  `{ "values": { ... } }` would be accepted too, so a backup can be restored.
- **CSV** as a convenient second format, one setting per row:

```csv
id,value
aprs.MyCallsign,KF0RLX
aprs.TncDataSpeed,2
gps.BatterySaver,true
```

## How it would work in the app

1. **Import profile…** in the title-bar menu (and/or "Open with" for a saved
   file) → Android's own file picker. No storage permission needed.
2. The app reads the file and shows a preview sheet: setting label, current value
   → new value, and any row it will not accept (unknown id, wrong type, out of
   range, duplicate, off-limits). Nothing is written.
3. **Stage all** puts the valid rows into the normal staged-changes list; the
   usual pinned **Apply & verify** then writes only the changed pages and reads
   each one back. **Revert** throws them away.
4. **Export settings as JSON** writes the current values to a file the user
   picks, using the same shape, for backups or to hand to someone else.

## Safety rules

- Pure data — no scripts, no eval, no commands in a profile.
- Import only stages; the single write path stays
  staged → Apply & verify → changed pages → read-back verify.
- The Bluetooth-off-over-Bluetooth guard still applies; high-risk flags still
  need the confirmation the app already has for them.
- A profile containing callsigns or coordinates is personal data — the file
  stays where the user puts it; the app does not upload anything.
- Unknown or invalid entries are reported, never guessed.

## Size of the job (estimate)

About 650–700 new/changed lines, **1–1.5 days** for JSON plus the preview and
export (another 2–4 hours for CSV), including tests:

- `domain/ProfileJson.kt` (new): parse, validate, convert to `Value`s, error list
- `ui/ProfileSheet.kt` (new): preview sheet + export
- `ui/SettingsViewModel.kt`: import/export/staging actions and state
- `ui/SettingsScreen.kt`: menu entry / intent handling
- `app/src/test/.../ProfileJsonTest.kt` (new)

Not planned: a scripting language inside the app or adding the Internet permission.

## Scripting today, if someone needs it now

The separate `thd75-web-console` project already has an HTTP API for a PC that has
the radio attached: `POST /api/apply` with `{"changes":[{"id":"...","value":...}]}`,
plus `GET /api/read`. That is the route for scripts until an in-app import exists.
