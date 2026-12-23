# PortPeek

A home screen widget that shows this phone's current wireless debugging IP and port. Android 11+.

- **Tap the port:** opens the Wireless debugging screen
- **`<>`:** opens Developer options
- **Refresh:** looks the port up again
- **Power:** turns wireless debugging on or off, after this one-time setup:

```bash
adb shell pm grant com.prasoon.portpeek android.permission.WRITE_SECURE_SETTINGS
```

Without that permission, the power button opens the app, which shows the command. Uninstalling the
app removes the permission.

## Build

```bash
./gradlew installDebug
```

## How it works

In short (the reasons are in [docs/DESIGN.md](docs/DESIGN.md)):

- `AdbWifi` finds the port by trying the phone's own high ports and sending each open one an adb
  hello. Only wireless debugging answers with `STLS`. It doesn't use mDNS (`NsdManager`): on
  Android 12, searching makes the system drop adb's advertisement.
- `WatchJob` runs when the `adb_wifi_enabled` setting changes, so the widget updates by itself.
- `OpenSettingsActivity` opens Settings the way the Quick Settings tile does.
