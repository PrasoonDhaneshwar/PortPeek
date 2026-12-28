# WiDebug

A home screen widget that shows your Android phone's current wireless debugging IP and port, so you
don't have to dig through Developer options before every `adb connect`.

![The widget showing an IP address and port](docs/screenshots/widget.png)

Needs Android 11 or later. No root. If your phone has never had debugging switched on, the app shows
you how, one step at a time.

## Screenshots

| Wireless debugging off | Dark theme | Smallest size |
|---|---|---|
| ![Widget showing Off](docs/screenshots/off.png) | ![Widget in dark theme](docs/screenshots/dark.png) | ![Smallest widget, with the port, Wireless debugging and Refresh](docs/screenshots/small.png) |

Make it taller and the port gets bigger:

![Tall widget with a large port and the buttons below it](docs/screenshots/large.png)

| Setup guide | Tap the port | Tap the Wi-Fi and bug button |
|---|---|---|
| ![App screen showing setup step 1](docs/screenshots/guide.png) | ![App screen with the port and buttons](docs/screenshots/app.png) | ![Wireless debugging in Settings](docs/screenshots/wireless.png) |

## Install

1. Download the APK from the [latest release](https://github.com/PrasoonDhaneshwar/PortPeek/releases/latest)
   and install it.
2. Open WiDebug and follow the steps until it shows a port.
3. Tap **Add widget to home screen**.
4. On your PC, run the `adb connect` command shown in the app. The first time,
   [pair the phone and PC](#if-it-says-failed-to-connect).

WiDebug used to be called PortPeek. It installs as a separate app, so if you have PortPeek, uninstall
it and add the new widget.

### If it says "failed to connect"

Your PC may not be paired with the phone, or the phone may have forgotten it. To pair:

1. On the phone, open Wireless debugging and tap **Pair device with pairing code**. Keep that dialog
   open.
2. On your PC, run `adb pair IP:PORT CODE` with the address and code from the dialog. This port isn't
   the one WiDebug shows.
3. Run `adb connect` again, with the port WiDebug shows.

### Connect with a script (Windows)

[scripts/connect.ps1](scripts/connect.ps1) finds the phone and connects. If they aren't paired, it
asks for the pairing code first. If it finds several phones, it asks which to connect, or connects them
all. Run it from this folder:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\connect.ps1
```

To run it with a double-click, make a desktop shortcut to this, with the full path to the script:

```powershell
powershell -ExecutionPolicy Bypass -File "C:\path\to\PortPeek\scripts\connect.ps1" -KeepOpen
```

It needs a recent `adb`. If it can't find your phone, it asks for the address WiDebug shows.

## What each part does

- **Tap the port:** opens the app, which has the `adb` commands to run
- **Wi-Fi and bug button:** opens the Wireless debugging screen
- **Refresh:** looks the port up again, for example after changing Wi-Fi networks

If Developer options is off, the widget says **Set up**. Tap it to open the guide.

The port also updates by itself when wireless debugging is switched on or off.

To switch wireless debugging on or off without opening Settings, add Android's own tile to Quick
Settings: in Developer options, open **Quick settings developer tiles** and turn on **Wireless
debugging**.

## Build

```bash
./gradlew installDebug
```

## How it works

In short (the reasons are in [docs/DESIGN.md](docs/DESIGN.md)):

- `PortScanner` finds the port by trying the phone's own high ports and sending each open one an adb
  hello. Only wireless debugging answers with `STLS`. It doesn't use mDNS (`NsdManager`): on
  Android 12, searching makes the system drop adb's advertisement.
- `WatchJob` runs when the `adb_wifi_enabled` setting changes, so the widget updates by itself.
- `OpenSettingsActivity` opens Settings the way the Quick Settings tile does.
- `scripts/connect.ps1` finds the phone with `adb mdns services`, on the PC.
