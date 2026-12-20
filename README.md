# AOD & StandBy (iOS-Style for Android)

Minimal, dependency-free Always-On Display and charging StandBy mode inspired by iOS 16–18, built with plain Java 8 (zero Gradle, zero AndroidX, zero third-party libraries).

## Download

Get the latest auto-built APK from [GitHub Releases](https://github.com/abuyahyo/aod-ios-style-android/releases/latest) (AOD Latest Build -> app.apk).

## Features

- Portrait Lock Screen & AOD with smooth ease-out transitions, micro-haptics, inline Alarm/Battery/Calendar widgets, Flashlight & Camera shortcuts, Android 12+ blur, and adaptive dark-room dimming.
- StandBy Mode (landscape on charger) with horizontal swipe across 3 clock styles: Stacked Duo, Analog Minimal (260dp), and Wide Digital (90sp), Calendar + MiniMonthView, Status + 78dp BatteryRingView, and red Night Mode.
- Compact iOS-style notification stack (tap to expand/collapse) and Now Playing card with album art, controls, and live track progress bar.
- Grouped iOS Settings UI with animated toggle switches, live Lock Screen mini-preview, focus presets, font/color/brightness customization, and collapsible diagnostics.
- OLED burn-in shift, pocket mode, face-down off, motion-to-wake, sleep schedule, low-battery cutoff, and dynamic charging pill.

## Build

Run ./build-apk.sh . with ANDROID_HOME and ANDROID_BUILD_TOOLS (Android SDK 36 / Build Tools 36.0.0, JDK 17). The signed APK is generated at build/app.apk.

## Permissions

- Display over other apps
- Ignore battery optimizations
- Notification access (on Android 13+, enable "Allow restricted settings" in App Info if blocked)
