# WiDebug design

Last updated: 2026-12-28, after version 1.2.

This document explains what WiDebug does, how it works and why it's built this way. Read it before
changing the code: several choices look odd until you know what was tried first. For setup and use,
see the [README](../README.md).

## The problem

Connecting to a phone with `adb connect` over Wi-Fi needs the phone's IP address and port. Android
picks a new random port each time wireless debugging is switched on, and shows it only deep inside
Settings: Developer options, then Wireless debugging.

WiDebug puts the current port on the home screen, one tap away from the Wireless debugging screen.

### The name

WiDebug is short for wireless debugging, and matches the widget's Wi-Fi and bug button. Versions 1.0 to
1.2 were called PortPeek, a name many tools for managing localhost ports also use.

The app ID changed too, from `com.prasoon.portpeek` to `com.prasoon.widebug`. Android treats that as a
different app, so WiDebug installs next to PortPeek instead of updating it. People coming from 1.2 or
earlier have to uninstall PortPeek and add the widget again.

### Goals

- Show the current IP address and port without opening Settings.
- Open the Wireless debugging screen in one tap.
- Stay correct by itself when wireless debugging is switched on or off.
- Guide people whose phone has never had debugging switched on.

### Not goals

- Switching wireless debugging on and off. See [No power button](#no-power-button).
- Pairing in the app. The Wireless debugging screen, one tap away, already does it. The app only
  explains how.
- Connecting the PC from the app. It shows the address; you run `adb connect` or the
  [PC script](#a-pc-script-for-pairing-and-connecting).
- Android TV. Many TVs use a fixed port (5555) and a different setting.
- Root, or Android 10 and older, which have no built-in wireless debugging.

## What the user sees

The widget is 3×1 by default. It can be resized down to about 2 cells wide, and made wider or taller.

| Part | Action |
|---|---|
| IP and port | Opens the app, which has the `adb` commands |
| Wireless debugging (Wi-Fi with a bug) | Opens the Wireless debugging screen |
| Refresh | Looks for the port again, showing "Finding…" for a moment |

While Developer options is off, the Wireless debugging button also opens the app, which shows the setup
guide.

Every size shows the address, the port and both buttons. Under 190dp wide, on Android 12 and later, the
widget uses `widget_narrow.xml`: the address gets the top line to itself, and the buttons sit beside the
port. Beside both lines, two buttons would cut off the address, and stacked, they don't fit a widget
as short as the Xiaomi's (57dp). The big text shrinks to fit, because "Tap to view" is wider than a port.
The cost is smaller buttons, 30dp wide. Android 11 always gets the wide layout, so a narrow widget there
can still cut off the address.

From 120dp tall, also on Android 12 and later, it uses `widget_large.xml`: the text grows to fill the
space, up to 80sp for the port, with the buttons below. Before that, a tall widget was mostly empty.
Limiting the height instead doesn't work everywhere. The Pixel launcher respects `maxResizeHeight` and
`resizeMode`, but HyperOS ignores both. Where width-only resizing is respected, a widget that is already
tall also can't be made shorter again.

If you add sizes, give each its own `RemoteViews`. Android stores the size on the object, so one shared
by two sizes only keeps the last.

| State | Small line | Big line |
|---|---|---|
| Developer options off | Wireless debugging | Set up |
| Off | Wireless debugging | Off |
| Searching | Wireless debugging | Finding… |
| Found | IP address | Port |
| On, but no Wi-Fi | Wireless debugging | No Wi-Fi |
| On, but not found | Wireless debugging | Tap to view |

The app has one screen. It shows the same state, the next setup step and a button to add the widget to
the home screen.

### Setup guide

The app shows only the next thing to do, with a button that opens the right Settings screen:

1. Turn on Developer options
2. Connect to Wi-Fi
3. Turn on Wireless debugging

After that it shows the `adb connect` command, and how to pair under "Failed to connect"?. There's
no Next button: the step is worked out from the phone's settings whenever they change, and each time
the app is opened or returned to. The app has no Refresh button for the same reason, only "Try
again" if no port is found.

## How it works

```
 Widget tap ──────► PortWidget ─────┐                        ┌──► Phone (settings, Wi-Fi address)
 Setting changes ─► WatchJob ───────┼──► PortRepository ─────┼──► PortScanner (finds the port)
 App open ────────► MainViewModel ──┘          │             └──► EndpointStore (last known port)
                                               ▼
                                           PortState ──► MainScreen and WidgetViews

 Wi-Fi button tap ────► OpenSettingsActivity ──► Android Settings
```

```
com.prasoon.widebug
├── MainActivity            Connects MainScreen to MainViewModel, opens Settings and adds the widget
├── PortWidget              Receives the widget's events: Refresh and updates
├── Dependencies            Builds the one PortRepository that everything shares
├── data                    Knows nothing about the screens or the widget
│   ├── Phone               Reads the phone's settings, and reports when they change
│   ├── PortScanner         Finds the port
│   ├── PortState           Everything the app and widget show, including the setup step and text
│   └── PortRepository      Holds the current PortState and runs one search at a time
├── ui
│   ├── MainScreen          What the app's only screen looks like
│   ├── MainScreenPreviews  A preview of every state of that screen
│   ├── MainViewModel       Refreshes while the app is open. Outlives rotation
│   └── OpenSettingsActivity  Invisible. Opens the right Settings screen, with a fallback
└── widget
    ├── WidgetViews         Draws the widget
    └── WatchJob            Refreshes when a watched setting changes, even if the app isn't running
```

Tests use the same folders.

### Finding the port

1. Get the phone's IPv4 address from its `wlan` network interface. If there's none, stop.
2. Try the last known port. This makes most refreshes almost instant.
3. Otherwise try every port from 30000 to 65535 on `127.0.0.1`, 4 at a time.
4. For each open port, send an adb `CNXN` (hello) packet. Wireless debugging answers `STLS`, a
   request to switch to TLS. No other reply counts.
5. Repeat until the time limit, because adb takes a moment to start after being switched on.

The connection closes after the reply. It never authenticates, and nothing leaves the phone.

### Updating by itself

`WatchJob` uses a JobScheduler content trigger on the `adb_wifi_enabled` and
`development_settings_enabled` settings, so no service has to stay running. The widget also
refreshes every 30 minutes, after a restart and after an app update. While the app is open,
`MainViewModel` watches the same settings itself.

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

### One repository, and no dependency injection library

The app, the widget and `WatchJob` can all search at the same time, so one shared `PortRepository`
holds the state and lets only one search run. The app is too small for Hilt, use-case classes or
modules: `Dependencies` builds everything. `Phone`, `PortFinder` and `EndpointStore` are
interfaces only so that tests can fake them.

### Refresh shows "Finding…" for at least 0.7 seconds

Checking the last known port takes a few milliseconds, so a tap changed nothing visible and people
thought the button was broken. Only taps wait like this. Automatic refreshes show "Finding…" only if
the last known port has stopped working.

### JobScheduler, not WorkManager

JobScheduler isn't deprecated, and WorkManager uses it underneath. With widgets, WorkManager can loop:
it disables one of its components when work ends, which makes Android call the widget's `onUpdate`,
which starts work again. See [issue 115575872](https://issuetracker.google.com/issues/115575872).

### `MainActivity` and `PortWidget` stay at the top level

Android knows placed widgets and home screen icons by their full class name. **Don't rename or move
these two classes**, or an update removes them from people's home screens. Other classes can move.

### `WatchJob` replaces jobs from older versions

Android keeps scheduled jobs when the app is updated. A job from 1.0 points to a class that has since
moved, so it never ran, and the widget stopped updating by itself. `WatchJob.start()` therefore checks
the class and the watched settings of the scheduled job, not only that there is one.

### Two job IDs that take turns

A content trigger fires once, so the job has to be scheduled again. Both simple ways fail:

- Scheduling the same ID during a run stops that run.
- Scheduling after `jobFinished()` missed changes, and left the widget showing "Off" while wireless
  debugging was on.

So each run first schedules the other ID, then searches.

### Compose for the app's screen, plain RemoteViews for the widget

The screen was plain XML until the setup guide gave it seven states, most of them hard to reach on a
real phone. In Compose, each state has a preview in `MainScreenPreviews.kt`. The cost is size: the release
APK went from 53 KB to 1.9 MB.

`MainScreen` only draws a `PortState` and never reads from the phone itself, so previews keep working.

The widget is still one row of text and buttons, so Glance would add more size for little gain.

### No power button

Up to 1.1, the widget had a button that switched wireless debugging on and off. It needed
`WRITE_SECURE_SETTINGS`, which Android never offers in a prompt, so it had to be granted over `adb` from
a PC. Without it, the button only opened the app, which was confusing. Android already has a Wireless
debugging tile for Quick Settings that needs no permission.

### Pairing help is always shown, and named after the error

The app can't tell whether a PC is paired, or that `adb connect` failed on it. So the pairing steps show
whenever there's a port, under the words `adb` prints. They were once a paragraph starting "First
time?", which is easy to miss when a phone has forgotten a PC that was paired before.

A drawn picture of the pairing row was tried and removed. Its English titles wouldn't match Settings on a
phone set to another language, and the app should support many languages.

### No pairing service like Shizuku's

Shizuku asks for the pairing code in a notification, but it pairs **itself** with the phone. The PC has
its own key, so it would still be refused.

### A PC script for pairing and connecting

`scripts/connect.ps1` does what Shizuku's notification does, but for the PC.

- It uses mDNS, unlike the app. The problem described above came from searching **on the phone**. If the
  phone isn't advertising, the script asks for the address WiDebug shows.
- It looks phones up with a second, temporary adb server. An old server that's already running can't
  do it (seen with adb 30.0.5), and restarting it would drop its connections. The final `adb connect`
  uses the normal server, so the phone stays connected.
- It looks up the pairing port after the code is typed, because each new dialog has a new port.

### The widget's button opens Wireless debugging, not Developer options

It used to be `<>`, and opened Developer options. Nothing showed what it did, and on this widget it was
taken for wireless debugging.

Tapping the port used to open Wireless debugging too. It now opens the app, because nothing else on the
widget did once setup was finished. Only the text is tappable, not the whole background: HyperOS then
treats the widget as one button, and screen readers can't reach the two inside it.

### Opening Settings

- **Wireless debugging:** sends the same intent as long-pressing its Quick Settings tile, then falls
  back to Developer options. HyperOS has its own tile, `AdbWirelessDebuggingDevelopmentTile`. Given the
  standard name, it opens Developer options without an error, so the app checks which tile exists.
- **The pairing row can't be highlighted or opened directly.** Sending the row's key
  (`adb_pair_method_code_pref`) from the app opened the right screen but highlighted nothing on an
  Android 16 emulator, a Xiaomi 15 Ultra or a POCO F1. The emulator's screen received the key and
  ignored it; the Xiaomi's Settings dropped it on the way. The code is a dialog in that screen, with no
  intent found that opens it.
- **Developer options and About phone:** use public intents, plus undocumented extras that scroll to
  the Wireless debugging or Build number row.

Neither the tile's class name nor the extras are public API, so a manufacturer or a future Android
version could break them. If the extras are ignored, the screen still opens at the top.

### One Back leaves

- **The app:** `MainActivity` is `singleTop`. Before that, opening it from the widget put a second copy
  over one already in the background, so it took two Backs to leave.
- **Wireless debugging:** Settings opens it on top of Developer options. On Android 12 that took two
  Backs. On Android 16, Developer options opened Wireless debugging again every time, so Back never
  left. `FLAG_ACTIVITY_NO_HISTORY` makes Settings drop Developer options.

### The guide can't switch Developer options on

Apps can't do that without `WRITE_SECURE_SETTINGS`, which itself needs `adb`. So the guide opens About
phone and explains what to tap. The row's name and place vary by brand, so Samsung and Xiaomi have
their own text. The Xiaomi text also mentions Build number, for phones running a custom ROM.

### Target SDK 36

Android 17 (API 37) adds a local network permission for apps that target it. WiDebug only connects
to `127.0.0.1`, so it may not be affected, but check that before raising the target.

## What has been tested

| Check | POCO F1, Android 12L | Emulator, Android 15 |
|---|---|---|
| Finds the right port | Yes, 2–3 seconds | Yes |
| Opens Wireless debugging | Yes, from the app | Yes |
| Opens Developer options at the row (now only the fallback) | Not tested | Yes |
| Widget at 2, 3 and 4 cells | 2 and 3 cells | Yes, on Android 16 |
| Tall widget | 3×2 | 2×2 and 4×2, on Android 16 |
| Updates when changed outside the app | Not tested | Yes |
| Updates after a restart | Not tested | Yes |

The setup guide was tested on an Android 16 emulator that had never had Developer options on: each
step, the widget's "Set up" state and its taps, and the widget updating by itself when Developer
options was switched on and off. The Samsung and Xiaomi instructions haven't been checked on those
phones, and the widget's "No Wi-Fi" text hasn't been seen in use.

The Compose screen was tested on the same emulator, in light, dark and landscape, and on the POCO F1
in dark theme. After the move to `PortRepository`, these were tested again on the emulator: the app
updating while open, Refresh, `WatchJob` three times in a row, and rotation. Refresh was also
tested on the POCO F1.

Updating from the published 1.0 was tested on the Android 16 emulator: the placed widget stayed, and
kept updating by itself without the app being opened. Repeat this after moving classes or changing
`WatchJob`.

Opening Wireless debugging was tested on a Xiaomi 15 Ultra (Android 17, HyperOS 4), from the app and
by tapping the port on the widget, which did that then. The app's button was tested again on the
Android 16 emulator, which has the standard tile.

`scripts/connect.ps1` was tested on the same Xiaomi for finding and connecting. Its pairing steps were
tested only with a fake `adb`.

Unit tests cover the setup steps, the text shown, the search rules, the view model and the `STLS`
check, which uses real local sockets. The widget, `WatchJob` and the screens have no automated tests.

Android 11 is untested, and so are heavily customised versions of Android other than HyperOS.
Refresh was reported not to work on a Xiaomi 15 Ultra. The cause is probably the missing feedback
described above, but that hasn't been checked on one.

## Known limitations

- Moving to another Wi-Fi network can leave an old IP address on the widget for up to 30 minutes.
  Refresh fixes it.
- If Android kills the app during a search, the widget can stay on "Finding…" until the next refresh.
- On a very slow or busy phone, the 6-second search can end before it reaches the port. Seen on an
  emulator that was installing updates. Refresh fixes it once the phone is less busy.
- Only interfaces named `wlan…` count as Wi-Fi.
- On a new Wi-Fi network, Android may ask for approval before wireless debugging turns on.
- After an unclean restart, Android may treat the app as never used and hold back `WatchJob`. Seen
  once, on the emulator.

## Ideas for later

None of these are planned.

- Refresh when the Wi-Fi network changes.
- Not a copy button for the `adb connect` command. It was tried, but the command is needed on the PC,
  not the phone.
- A PC script for macOS and Linux. `scripts/connect.ps1` is written for Windows.
- A dedicated signing key. See [Releases](#releases).

## Working on it

- **Versions:** Gradle 9.4.1, Android Gradle Plugin 9.1.0 (which includes Kotlin support, so there's
  no separate Kotlin plugin), minimum SDK 30, target SDK 36.
- **Compose:** the Compose compiler plugin has to match the Android plugin's Kotlin version (2.2.10).
  Compose BOM 2026.09.00 and later need compile SDK 37, and so a newer Android Gradle Plugin.
- **Java:** command-line builds were tested with the Java bundled with Android Studio. Set
  `JAVA_HOME` to its `jbr` folder.
- **Test:** `./gradlew testDebugUnitTest`
- **Build and lint:** `./gradlew assembleDebug lintDebug`, or `assembleRelease` for the optimised build
- **Testing with wireless debugging off:** use an emulator, or a phone connected by USB. Switching it
  off drops a wireless `adb` connection.
- **Checking the port shown:** compare it with the Wireless debugging screen. On the emulator,
  `adb shell ss -tln` also lists it.

## Releases

Release builds are shrunk with R8 and can't be debugged. They're signed with the key described in
`keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), which is kept out of
Git. Without that file they use the building PC's Android debug key.

**Versions 1.0 to 1.2 are signed with a debug key**, the one on the main development PC. Keeping it for
1.1 was deliberate: Android only installs an update signed with the same key, so moving to a dedicated
one means uninstalling once and adding the widget again. The sooner that happens, the fewer people it
affects. The first WiDebug release is the best time: its new app ID means everyone reinstalls anyway.

Until then, back up `~/.android/debug.keystore`. Without it, nobody can update. A release built on
another PC uses that PC's debug key, so compare it with the last release using
`apksigner verify --print-certs`.
