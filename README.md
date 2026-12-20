# iOS-Style AOD, StandBy & Home Launcher for Android

Lightweight, root-free Android app built to mirror **iOS Always-On Display (AOD)**, **StandBy mode**, and an optional **iOS-style Home Launcher** — focusing on fluid motion, calm behavior, and stock-OS feel.

Built in **100% pure Java 8** (`minSdk 26`, `targetSdk 36`) with **zero Gradle, zero AndroidX, and zero third-party dependencies**.

## Download Latest APK

Every push to `main` automatically builds and publishes a signed APK via GitHub Actions:

- **[Latest Release (`AOD Latest Build` → `app.apk`)](https://github.com/abuyahyo/aod-ios-style-android/releases/latest)**
- **[All Releases](https://github.com/abuyahyo/aod-ios-style-android/releases)**
- **[GitHub Actions Builds](https://github.com/abuyahyo/aod-ios-style-android/actions)**

## Features

### Always-On Display (Portrait)
- **Lock Screen ↔ AOD smooth dimming** (`900ms` fade) with a neutral OLED black scrim.
- **Undistorted typography** (`sans-serif-condensed` Bold) with Lock Screen customizer (font, color, size preset, widgets, Focus presets: `Обычный / Работа / Сон`).
- **Inline Lock Screen widgets**: alarm pill, battery ring, mini date chip.
- **One-Screen Unlock**: swipe up triggers `KeyguardManager.requestDismissKeyguard()` with a `160ms` zoom-fade straight to unlock/home.
- **Double-Tap-to-Dim**: double-tap while awake to fade smoothly back to deep AOD (`280ms`).
- **Dynamic Island Toast Banner**: compact notification pill slides down on new notifications, lingers `3.5s`, and tucks back up.
- **Peek-to-Expand Notification Stack**: tap `Ещё N` or the stack rim to reveal up to 4 notifications with staggered `35ms` spring animation.
- **Now Playing card**: album art, live track progress bar, and pure-white vector `PREV / PLAY / PAUSE / NEXT` controls.
- **iOS Press-and-Hold shortcuts**: Flashlight and Camera require a `280ms` hold with spring bounce and `LONG_PRESS` haptic.
- **Charging Plug-In Haptic Ritual**: two-beat haptic pulse + Dynamic Island charging pill ripple.

### StandBy Mode (Landscape Charging)
- **3 swipeable screens** with dot indicator: *Stacked Duo*, *Analog Minimal*, and *Wide Digital*.
- **Horizontal widgets**: Calendar card with `MiniMonthView` and Status card with vector glyphs & battery ring.
- **True Red-Shift Night Mode**: hardware-layer monochrome deep-red `ColorMatrixColorFilter` converts clocks, icons, and album art in pitch darkness.

### Integrated iOS Home Launcher (Optional)
- Protects `AodService` from aggressive OEM background killing when set as default `HOME` via `СИСТЕМА → iOS Лаунчер (Домой)`.
- **Unlock-to-Home cascade animation** (`scale 1.06 → 1.0`, `340ms`, GPU `.withLayer()`).
- **Top glass widgets** (Date/Calendar + Battery/Alarm) and **dense 4-column squircle app grid** (20 apps on page 1).
- **120Hz fluidity**: custom `IOS_EASE` `ValueAnimator` page snapping, GPU `.withLayer()` transitions, and icon bloom launch (`ActivityOptions.makeScaleUpAnimation`).
- **Spotlight Search**: swipe down anywhere or tap `Поиск` for live app search over an API 31+ `RenderEffect` blurred backdrop.
- **Customizable frosted Dock**: pin/unpin up to 4 apps persistently from the dark iOS Context Menu.
- **Persistent Jiggle Edit Mode**: long-press any app → *Изменить порядок* to swap apps across pages and save automatically.

### Smart Protections (Always Active, Zero UI Clutter)
- **Pocket & Face-Down True Auto-Off**: `200ms` fade to pure black + full touch blocking via `dispatchTouchEvent`.
- **Raise-to-Bright tilt glance**: accelerometer tilt detection (`28°–115°`) smoothly brightens when picked up and dims when placed flat.
- **Call-Safe Auto-Suppressor**: pauses/closes AOD during carrier and VoIP calls via `AudioManager.getMode()`.
- **OLED burn-in shift** and **`15%` low-battery auto-shutoff**.

## Permissions Used
- **Notification Access (`NotificationListenerService`)**: renders notifications and Now Playing media controls.
- **Accessibility Service (optional)**: calibrates clock alignment on the system Lock Screen without root.
- **`QUERY_ALL_PACKAGES`**: lists launchable apps inside the optional Home Launcher.
- **Camera / Flashlight**: powers the bottom-left Lock Screen torch shortcut.
- **Foreground Service**: keeps AOD monitoring responsive.

## Non-Root Notes
- No root is required (safe for banking apps and Play Integrity).
- On OEM skins like Honor MagicOS, disable the built-in system AOD once in system settings to avoid overlapping AOD layers.

## Building Locally
Requirements: JDK 17+, Android SDK Platform 36, Build Tools 36.0.0.

    ./build-apk.sh

Output APK is written to `build/app.apk`.
