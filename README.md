# GPS Compass Widget for ATOTO Android Head Units

A GPS-only compass app and widget for Android car head units.

This project was built for an ATOTO S8G2104PR Android 10 head unit that does **not** have a built-in magnetometer/compass sensor. Instead of using a magnetic compass, it uses GPS bearing to show the vehicle's direction of travel.

The app includes a foreground GPS service, widget updates, restart helpers, boot receivers, and ATOTO specific keepalive workarounds.

## Features

- GPS-only compass heading
- Android home-screen widget
- 8 direction labels:
  - `N`
  - `NE`
  - `E`
  - `SE`
  - `S`
  - `SW`
  - `W`
  - `NW`
- Holds the last known heading when stopped or moving too slowly
- Foreground GPS service
- Keepalive service
- Boot restart receiver
- Widget-tap restart behavior
- ADB restart receiver
- ATOTO reverse camera detection

## Important limitation

GPS bearing is **direction of travel**, not the physical direction the front of the car is pointing.

That means:

- Driving forward north = GPS reports north
- Backing up south while the car faces north = GPS reports south

To avoid corrupting the compass heading while reversing, this app watches for the backup camera signal used on the tested ATOTO/SYU unit.

## Tested head unit environment

This was developed for an ATOTO Android head unit with SYU/FYT-style system apps.

Known device details from testing:

```text
Android version: 10
Device/model family: S8G2104PR / ums512_1h10_Natv / ums512_1h10
Build fingerprint: SPRD/ums512_1h10_Natv/ums512_1h10:10/QP1A.190711.020/38511:user/release-keys
```

The head unit only reported this sensor:

```text
Dynamic Sensor Manager
type: android.sensor.dynamic_sensor_meta
```

It did **not** report a magnetometer, accelerometer, gyro, orientation sensor, or rotation vector sensor. That is why this app uses GPS only.

## Package name

```text
com.orbitaldelta.gpscompass
```

## Reverse camera behavior on ATOTO/SYU

On the tested unit, the normal Android foreground activity did **not** change when the car was put into reverse. Android still reported Settings as the focused/resumed activity during testing.

The useful signal was found through:

```powershell
.\adb.exe shell dumpsys media.camera | Select-String "Active Camera Clients|Camera ID:|Client Package Name|Device 0 is|Device 1 is|Device 2 is|Client package|open"
```

When reverse was active, the head unit reported:

```text
Camera ID: 1
Client Package Name: com.syu.us
Device 1 is open
```

So this app watches Android camera availability for:

```text
Camera ID 1
```

When Camera ID 1 becomes unavailable/open, the app treats that as the reverse camera being active and holds the last known heading.

When Camera ID 1 becomes available again, GPS heading updates resume.

### What about the regular rear camera app?

If the regular rear camera app also opens Camera ID 1, the compass will hold the heading while that app is open too.

That is intentional for this build. The app is watching camera usage, not the reverse wire directly.

## Speed threshold

This app also ignores very low-speed GPS movement.

Current threshold:

```text
1.0 m/s
about 2.2 mph
```

Current logic:

```text
If Camera ID 1 / reverse camera is active:
    hold last heading

Else if speed is below about 2.2 mph:
    hold last heading

Else:
    update heading from GPS
```

This prevents parked GPS drift from changing the compass while still allowing slow forward movement, such as pulling into a driveway, to update the heading.

## Building

Open the project folder in Android Studio.

Then build the debug APK:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install with ADB from PowerShell:

```powershell
.\adb.exe install -r app\build\outputs\apk\debug\app-debug.apk
```

## First-run permission setup

After installing, grant the app the permissions it needs.

```powershell
.\adb.exe shell pm grant com.orbitaldelta.gpscompass android.permission.ACCESS_FINE_LOCATION
.\adb.exe shell pm grant com.orbitaldelta.gpscompass android.permission.ACCESS_COARSE_LOCATION
.\adb.exe shell pm grant com.orbitaldelta.gpscompass android.permission.CAMERA
```

Try granting background location too:

```powershell
.\adb.exe shell pm grant com.orbitaldelta.gpscompass android.permission.ACCESS_BACKGROUND_LOCATION
```

Some Android builds may reject `ACCESS_BACKGROUND_LOCATION` depending on target SDK / firmware behavior. If it fails, continue with the rest of the setup.

## Device idle / Doze whitelist

Add the app to the device idle whitelist:

```powershell
.\adb.exe shell dumpsys deviceidle whitelist +com.orbitaldelta.gpscompass
```

Check that it was added:

```powershell
.\adb.exe shell dumpsys deviceidle whitelist | Select-String "gpscompass"
```

Expected output should include something like:

```text
com.orbitaldelta.gpscompass
```

or:

```text
user,com.orbitaldelta.gpscompass,<uid>
```

## AppOps background allowances

Set the useful background/foreground service app ops:

```powershell
.\adb.exe shell cmd appops set com.orbitaldelta.gpscompass RUN_IN_BACKGROUND allow
.\adb.exe shell cmd appops set com.orbitaldelta.gpscompass RUN_ANY_IN_BACKGROUND allow
.\adb.exe shell cmd appops set com.orbitaldelta.gpscompass START_FOREGROUND allow
.\adb.exe shell cmd appops set com.orbitaldelta.gpscompass WAKE_LOCK allow
```

Check AppOps:

```powershell
.\adb.exe shell cmd appops get com.orbitaldelta.gpscompass
```

Some head unit builds do not support every AppOps name. If one command fails with `Unknown operation string`, skip that specific op and continue.

## Standby bucket

Set the app standby bucket to active:

```powershell
.\adb.exe shell am set-standby-bucket com.orbitaldelta.gpscompass active
```

Check it:

```powershell
.\adb.exe shell am get-standby-bucket com.orbitaldelta.gpscompass
```

## Starting / restarting without opening the app

The app includes an exported receiver that restarts the GPS and keepalive services without launching the main UI.

Restart via broadcast:

```powershell
.\adb.exe shell am broadcast -a com.orbitaldelta.gpscompass.START_ALL -n com.orbitaldelta.gpscompass/.CompassStartReceiver
```

Alternative no-display activity restart:

```powershell
.\adb.exe shell am start -n com.orbitaldelta.gpscompass/.StartCompassActivity
```

You can also manually start the services:

```powershell
.\adb.exe shell am startservice -n com.orbitaldelta.gpscompass/.AtotoKeepAliveService
.\adb.exe shell am startservice -n com.orbitaldelta.gpscompass/.CompassGpsService
```

The widget itself also restarts the keepalive/GPS chain when tapped.

## Checking whether services are running

Check services:

```powershell
.\adb.exe shell dumpsys activity services com.orbitaldelta.gpscompass
```

Check the process:

```powershell
.\adb.exe shell ps -A | Select-String "gpscompass"
```

You ideally want to see services like:

```text
AtotoKeepAliveService
CompassGpsService
```

## Checking the notification / foreground service

```powershell
.\adb.exe shell dumpsys notification | Select-String "GPS Compass|gpscompass"
```

## Checking reverse camera state

When not in reverse:

```powershell
.\adb.exe shell dumpsys media.camera | Select-String "Active Camera Clients|Camera ID:|Client Package Name|Device 0 is|Device 1 is|Device 2 is|Client package|open"
```

When reverse camera is active, the tested ATOTO unit showed:

```text
Camera ID: 1
Client Package Name: com.syu.us
Device 1 is open
```

If your head unit uses a different camera ID, update this constant in:

```text
app/src/main/java/com/orbitaldelta/gpscompass/ReverseCameraMonitor.java
```

Current value:

```java
public static final String REVERSE_CAMERA_ID = "1";
```

## ATOTO/SYU-specific notes

The tested head unit had several vendor/system packages involved in background survival and car integrations:

```text
com.atoto.keepaliveservice
com.atoto.uvc2camera
com.syu.ms
com.syu.us
com.syu.ss
com.syu.canbus
```

Important observations:

- `com.atoto.uvc2camera` runs as a foreground service, but it appears to run all the time.
- Therefore, watching `com.atoto.uvc2camera` alone is **not** a reliable reverse indicator.
- During reverse, `dumpsys media.camera` showed Camera ID 1 open by `com.syu.us`.
- The compass app therefore watches Camera ID 1 availability instead of just watching a process name.
- The head unit may use OEM memory cleanup / app background rules beyond normal Android battery optimization.
- The ADB whitelist and AppOps commands help, but OEM background settings may still matter.

Look in the head unit settings for anything named:

```text
Auto start
Keep alive
Background app management
Battery optimization
Power saving
Memory cleanup
App protection
```

If available, allow/protect the GPS Compass app there too.

## Useful full setup block

From your `platform-tools` folder in PowerShell:

```powershell
.\adb.exe install -r app\build\outputs\apk\debug\app-debug.apk

.\adb.exe shell pm grant com.orbitaldelta.gpscompass android.permission.ACCESS_FINE_LOCATION
.\adb.exe shell pm grant com.orbitaldelta.gpscompass android.permission.ACCESS_COARSE_LOCATION
.\adb.exe shell pm grant com.orbitaldelta.gpscompass android.permission.CAMERA
.\adb.exe shell pm grant com.orbitaldelta.gpscompass android.permission.ACCESS_BACKGROUND_LOCATION

.\adb.exe shell dumpsys deviceidle whitelist +com.orbitaldelta.gpscompass

.\adb.exe shell cmd appops set com.orbitaldelta.gpscompass RUN_IN_BACKGROUND allow
.\adb.exe shell cmd appops set com.orbitaldelta.gpscompass RUN_ANY_IN_BACKGROUND allow
.\adb.exe shell cmd appops set com.orbitaldelta.gpscompass START_FOREGROUND allow
.\adb.exe shell cmd appops set com.orbitaldelta.gpscompass WAKE_LOCK allow

.\adb.exe shell am set-standby-bucket com.orbitaldelta.gpscompass active

.\adb.exe shell am broadcast -a com.orbitaldelta.gpscompass.START_ALL -n com.orbitaldelta.gpscompass/.CompassStartReceiver
```

If `ACCESS_BACKGROUND_LOCATION` or any AppOps command fails, continue with the remaining commands.

## Useful verification block

```powershell
.\adb.exe shell dumpsys deviceidle whitelist | Select-String "gpscompass"
.\adb.exe shell cmd appops get com.orbitaldelta.gpscompass
.\adb.exe shell am get-standby-bucket com.orbitaldelta.gpscompass
.\adb.exe shell dumpsys activity services com.orbitaldelta.gpscompass
.\adb.exe shell ps -A | Select-String "gpscompass"
.\adb.exe shell dumpsys notification | Select-String "GPS Compass|gpscompass"
```

## Project structure

```text
GpsCompass/
├── app/
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/orbitaldelta/gpscompass/
│       │   ├── MainActivity.java
│       │   ├── CompassGpsService.java
│       │   ├── AtotoKeepAliveService.java
│       │   ├── BootReceiver.java
│       │   ├── CompassStartReceiver.java
│       │   ├── KeepAliveReceiver.java
│       │   ├── KeepAliveTools.java
│       │   ├── ReverseCameraMonitor.java
│       │   ├── StartCompassActivity.java
│       │   ├── CompassWidgetProvider.java
│       │   └── CompassDisplayView.java
│       └── res/
├── build.gradle
├── settings.gradle
└── README.md
```
