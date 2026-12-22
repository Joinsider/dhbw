<!--
SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
SPDX-License-Identifier: AGPL-3.0-or-later
-->

# Maintenance status

The apps show a banner when Dualis is in maintenance, and announce a planned maintenance up to
three days ahead. Two sources feed it, combined in `MaintenanceMonitor` (`:data`):

1. **The maintenance flag**: `status/maintenance.json` in this repository, fetched from
   `https://raw.githubusercontent.com/Joinsider/dhbw/main/status/maintenance.json`. A commit to
   `main` reaches the apps within about 35 minutes (raw.githubusercontent.com caches for about
   five minutes, and the apps keep a fetched copy for 30). No release is needed.
2. **What Dualis answers**: a 503, or a page that is not the one asked for and says Dualis is
   switched off (`MaintenancePageDetector`). A detection lasts 30 minutes, and the next real page
   ends it.

## The file

```json
{
  "version": 1,
  "maintenance": false,
  "until": null,
  "message": { "de": "…", "en": "…" },
  "windows": [
    {
      "from": "2026-12-23T16:00:00+01:00",
      "until": "2026-12-28T12:00:00+01:00",
      "message": { "de": "…", "en": "…" }
    }
  ]
}
```

- `windows`: announced periods. Each one is shown as "Geplante Dualis-Wartung" from three days
  before `from`, and as maintenance between `from` and `until`. `until` may be left out if the end
  is unknown. Times are ISO 8601 **with an offset**. A window whose times do not parse is ignored.
- `maintenance: true`: maintenance now, with no window, for an outage nobody announced. It ends at
  the top-level `until` if one is given, otherwise only when the flag is set back to `false`.
- `message`: optional, per language. It replaces the app's own text in the banner. It is shown
  as plain text, at most 300 characters, and never as a link.
- Unknown fields are ignored, so the format can grow.

A file that does not parse is treated as "not fetched", and the last good copy stays in use.

## What the app does during maintenance

- Shows the banner on the login screen and in the app. The cached timetable and grades stay
  visible.
- The hourly background check asks Dualis nothing. It records "Dualis in Wartung" as the last
  check. Reminders keep working, because they come from the cache.
- **Nothing is sent to Dualis**: no page, no download, no login, not even one the user starts by
  hand. What a half-switched-off Dualis does with a password is unknown, and a locked account is
  the one outcome that must not happen. The gate sits in `DualisApiClient` and
  `AuthenticationService.login`, and `ReAuthenticator` stops before it clears the session, so the
  session the app holds survives the maintenance.
- Maintenance that Dualis reported itself (a 503 or a maintenance page) lapses after 30 minutes.
  The app then tries once more, and a single maintenance answer closes the gate again. A
  maintenance from the flag ends at the window's `until`; if Dualis is back early, shorten the
  window and push.
- If maintenance begins while a login is under way, a rejection of that login does **not** count
  towards `AutoLoginGuard`. Dualis' pages carry the login form, and two such "rejections" used to
  close the automatic login for every user.

## Privacy

The request carries no account, no device id and no cookie. It sends the same User-Agent for
everyone. Settings → "Wartungshinweise" switches the flag off entirely, which also drops the last
fetched copy. Detection from Dualis' own answers keeps working without it.

## Trying it out

The key `debug_simulate_maintenance` in the platform settings, set to `"true"`, simulates a
maintenance without touching the flag:

- **macOS / iOS**: start the app with the launch argument `-debug_simulate_maintenance true` (Xcode
  scheme → Arguments). Launch arguments land in `NSUserDefaults`, which is where the settings live.
- **Desktop (JVM)**: set the key in `java.util.prefs` for the app's node.
- **Android (debug build)**: write `debug_simulate_maintenance` = `true` into the
  `dualis_settings` shared preferences, for example with `adb shell run-as`.

To try a real flag file before it goes to `main`, set `debug_maintenance_flag_url` the same way
to the URL of a test copy, for example one served locally:

```bash
jwebserver -b 127.0.0.1 -p 8765 -d /path/to/folder-with-maintenance.json
```

with `debug_maintenance_flag_url` = `http://127.0.0.1:8765/maintenance.json`. The app then fetches
that file through the same code path as the published one. A plain `http://` URL works on the
desktop. On iOS and Android, cleartext may be refused by the platform, so use an `https://` URL there.

The stored copy remembers which URL it came from. Setting or removing the key therefore drops the
copy and fetches again on the next check, so a test flag never outlives the test. Restart the
app, or switch Settings → "Wartungshinweise" off and on, to fetch at once.

`status/maintenance.json` itself is read by `PublishedMaintenanceFlagTest` (`:data:desktopTest`).
It fails CI when the file does not parse, a window has a time without an offset or ends before
it starts, or a message lacks `de`/`en` or is longer than 300 characters. The app would ignore
or cut such a file without anyone noticing.
