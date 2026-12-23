# PortPeek design

Last updated: 2026-12-23, version 1.0.

This document explains what PortPeek does, how it works and why it's built this way. Read it before
changing the code: several choices look odd until you know what was tried first. For setup and use,
see the [README](../README.md).

## The problem

Connecting to a phone with `adb connect` over Wi-Fi needs the phone's IP address and port. Android
picks a new random port each time wireless debugging is switched on, and shows it only deep inside
Settings: Developer options, then Wireless debugging.

PortPeek puts the current port on the home screen, one tap away from those Settings screens.

### Goals

- Show the current IP address and port without opening Settings.
- Open the Wireless debugging screen or Developer options in one tap.
- Stay correct by itself when wireless debugging is switched on or off.
- Optionally switch wireless debugging on and off.

### Not goals

- Pairing. The Wireless debugging screen, one tap away, already does it.
- Connecting the PC. The app shows the address; you still run `adb connect`.
- Android TV. Many TVs use a fixed port (5555) and a different setting.
- Root, or Android 10 and older, which have no built-in wireless debugging.

## What the user sees

The widget is 4×1 by default and can be resized.

| Part | Action |
|---|---|
| IP and port | Opens the Wireless debugging screen |
| `<>` | Opens Developer options, scrolled to the Wireless debugging row |
| Refresh | Looks for the port again |
| Power | Switches wireless debugging. Without the permission, opens the app, which explains how to grant it |

On Android 12 and later, a widget narrower than 230dp shows only the address and Refresh.

| State | Small line | Big line |
|---|---|---|
| Off | Wireless debugging | Off |
| Searching | Wireless debugging | Finding… |
| Found | IP address | Port |
| On, but not found | Wireless debugging | Tap to view |

The app has one screen. It shows the same state, adds the widget to the home screen, and shows the
`adb` command for the power button.

## How it works

```
 Widget tap ──────────► PortWidget ──┐
 Setting changes ─────► WatchJob ────┼──► PortState.refresh() ──► AdbWifi.findEndpoint()
 App opened ──────────► MainActivity ┘          │
                                                └──► saves the result, then PortWidget.draw()

 Port or <> tapped ───► OpenSettingsActivity ──► Android Settings
```

| File | Job |
|---|---|
| `AdbWifi` | Reads and writes the `adb_wifi_enabled` setting, and finds the port |
| `PortState` | Runs one search at a time, saves the last result, and chooses the text to show |
| `PortWidget` | Draws the widget and handles Refresh and Power |
| `WatchJob` | Refreshes when the setting changes, even if the app isn't running |
| `OpenSettingsActivity` | Invisible. Opens the right Settings screen, with a fallback |
| `MainActivity` | The app's only screen |

### Finding the port

1. Get the phone's IPv4 address from its `wlan` network interface. If there's none, stop.
2. Try the last known port. This makes most refreshes almost instant.
3. Otherwise try every port from 30000 to 65535 on `127.0.0.1`, using 4 threads.
4. For each open port, send an adb `CNXN` (hello) packet. Wireless debugging answers `STLS`, a
   request to switch to TLS. No other reply counts.
5. Repeat until the time limit, because adb takes a moment to start after being switched on.

The connection closes after the reply. It never authenticates, and nothing leaves the phone.

### Updating by itself

`WatchJob` uses a JobScheduler content trigger on the `adb_wifi_enabled` setting, so no service has
to stay running. The widget also refreshes every 30 minutes, after a restart and after an app update.

### Time limits

- **Taps:** 6 seconds. Android allows a foreground broadcast about 10 seconds. If a search is
  already running, the tap doesn't start or wait for another one.
- **`WatchJob`:** 30 seconds, because a phone that has just started up is slow.

## Decisions, and why

### Check local ports instead of using mDNS

adb advertises its port over mDNS as `_adb-tls-connect._tcp`, so `NsdManager` looks like the obvious
tool. The first version used it. On an Android 12L phone, it worked once and then failed every time.

The log showed why. The system stops its shared mDNS daemon about 10 seconds after the last search
ends. After that, adb's advertisement was gone, so **searching for the port hid it**. It probably
comes back only when wireless debugging is next switched on.

Checking local ports doesn't depend on mDNS. It found the right port in 4 out of 4 searches from
scratch on the same phone. **Don't go back to `NsdManager`** without testing repeated searches, at
least 10 seconds apart, on Android 12.

### Two job IDs that take turns

A content trigger fires once, so the job has to be scheduled again. Both simple ways fail:

- Scheduling the same ID during a run stops that run.
- Scheduling after `jobFinished()` missed changes, and left the widget showing "Off" while wireless
  debugging was on.

So each run first schedules the other ID, then searches.

### Plain RemoteViews, with no libraries

The widget is one row of text and buttons, and the app is one simple screen. Glance and Compose would
add dependencies and size for little gain. Reconsider this if the interface grows.

### `WRITE_SECURE_SETTINGS` is optional

Only the power button needs it. Android never offers this permission in a prompt, so it has to be
granted over `adb`. Everything else works without it.

### Opening Settings

- **Wireless debugging:** sends the same intent as long-pressing its Quick Settings tile, then falls
  back to Developer options.
- **Developer options:** uses a public intent, plus undocumented extras that scroll to the row.

Neither the tile's class name nor the extras are public API, so a manufacturer or a future Android
version could break them. If the extras are ignored, Developer options still opens at the top.

### Target SDK 36

Android 17 (API 37) adds a local network permission for apps that target it. PortPeek only connects
to `127.0.0.1`, so it may not be affected, but check that before raising the target.

## What has been tested

| Check | POCO F1, Android 12L | Emulator, Android 15 |
|---|---|---|
| Finds the right port | Yes, 2–3 seconds | Yes |
| Opens Wireless debugging | Yes, from the app | Yes |
| Opens Developer options at the row | Not tested | Yes |
| Widget at both sizes | Not tested | Yes |
| Power button | Not tested | Yes, port shown in 5–16 seconds |
| Updates when changed outside the app | Not tested | Yes |
| Updates after a restart | Not tested | Yes |

There are no automated tests yet. Android 11, Android 16 and heavily customised versions of Android
are untested.

## Known limitations

- Moving to another Wi-Fi network can leave an old IP address on the widget for up to 30 minutes.
  Refresh fixes it.
- If Android stops the app during a search, the widget can stay on "Finding…" until the next refresh.
- Only interfaces named `wlan…` count as Wi-Fi.
- On a new Wi-Fi network, Android may ask for approval before wireless debugging turns on.
- After an unclean restart, Android may treat the app as never used and hold back `WatchJob`. Seen
  once, on the emulator.

## Ideas for later

None of these are planned.

- Unit tests for the `STLS` check, using a fake local server.
- Refresh when the Wi-Fi network changes.
- A PC-side script, so that connecting is one step too.
- A dedicated signing key. See [Releases](#releases).

## Working on it

- **Versions:** Gradle 9.4.1, Android Gradle Plugin 9.1.0 (which includes Kotlin support, so there's
  no separate Kotlin plugin), minimum SDK 30, target SDK 36.
- **Java:** command-line builds were tested with the Java bundled with Android Studio. Set
  `JAVA_HOME` to its `jbr` folder.
- **Build and lint:** `./gradlew assembleDebug lintDebug`, or `assembleRelease` for the optimised build
- **Testing the power button:** use an emulator, or a phone connected by USB. Switching wireless
  debugging off drops a wireless `adb` connection.
- **Checking the port shown:** compare it with the Wireless debugging screen. On the emulator,
  `adb shell ss -tln` also lists it.

## Releases

Release builds are shrunk with R8 and can't be debugged. They're signed with the key described in
`keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), which is kept out of
Git. Without that file they use the building PC's Android debug key.

**Version 1.0 was signed with a debug key.** Android only installs an update signed with the same key,
so moving to a dedicated key means uninstalling once, adding the widget again and granting the
permission again. The sooner that happens, the fewer people it affects.
