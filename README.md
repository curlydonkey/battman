# BattMan

An Android app (Kotlin, Jetpack Compose, Material 3) that shows detailed battery information and real-time power use. It needs no permissions.

## What it shows

- **Live power** in watts (voltage × current), with charging in green and draining in orange
- **Live graph** of the last 300 samples, switchable between power, current, voltage and temperature
- **Live readings**: current now and average, voltage, temperature, time to empty or to full
- **Capacity**: level, remaining mAh, estimated full-charge capacity, design capacity, estimated health %, charge cycles (Android 14+), energy counter
- **Status**: charging state, power source, health, chemistry
- **Session stats**: average power, peak draw and peak charge, energy drawn and charged since you opened the app

It samples only while the screen is visible (every 0.5, 1, 2 or 5 s), so it uses no battery in the background.

## Build

Open this folder in Android Studio (Ladybug or newer), let Gradle sync, then Run on a phone. The project uses AGP 8.7, Kotlin 2.0, compileSdk 34 and minSdk 26 (Android 8.0).

From the command line (needs JDK 17+ as JAVA_HOME): `./gradlew assembleDebug`. The APK lands in `app/build/outputs/apk/debug/`.

## Device quirks it handles

- **Current unit**: Android specifies microamps, but some phones (notably some Samsungs) report milliamps. The app detects this. You can override it under ⋮ → Measurement settings.
- **Current sign**: the API says positive means charging, but some kernels invert it. The app learns the sign the first time the phone runs on battery, and you can override it.
- **Design capacity** has no public API. It is read by reflection from the framework's `PowerProfile` and shows "Not reported" where that fails. Health % needs both it and the charge counter.
- **Emulators** report fake or zero current. Use a real device.
