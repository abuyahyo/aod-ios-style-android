# MagicOS-Aligned AOD & StandBy for Android

Lightweight, root-free Android app focused on a MagicOS-aligned Always-On Display, flexible StandBy mode, fluid motion, and calm system-like behavior.

Built in **100% pure Java 8** (`minSdk 26`, `targetSdk 36`) with **zero Gradle, zero AndroidX, and zero third-party dependencies**.

## Download Latest APK

Every push to `main` automatically builds and publishes a signed APK via GitHub Actions:

- **[Latest Release (`AOD Latest Build` → `app.apk`)](https://github.com/abuyahyo/aod-ios-style-android/releases/latest)**
- **[All Releases](https://github.com/abuyahyo/aod-ios-style-android/releases)**
- **[GitHub Actions Builds](https://github.com/abuyahyo/aod-ios-style-android/actions)**

## Features

### Always-On Display (Portrait)
- **Lock Screen ↔ AOD smooth dimming** (`900ms` fade) with a neutral OLED black scrim.
- **MagicOS-aligned default clock**: system sans-serif typography with no in-app font, color, or size picker; optional Accessibility detection uses the system clock metrics.
- **MagicOS-style lock screen content**: date, clock, notifications, media, and shortcuts without the iOS widget strip.
- **One-Screen Unlock**: swipe up triggers `KeyguardManager.requestDismissKeyguard()` with a `160ms` zoom-fade straight to unlock/home.
- **Double-Tap-to-Dim**: double-tap while awake to fade smoothly back to deep AOD (`280ms`).
- **Dynamic Island Toast Banner**: compact notification pill slides down on new notifications, lingers `3.5s`, and tucks back up.
- **Peek-to-Expand Notification Stack**: tap `Ещё N` or the stack rim to reveal up to 4 notifications with staggered `35ms` spring animation.
- **Now Playing card**: album art, live track progress bar, and pure-white vector `PREV / PLAY / PAUSE / NEXT` controls.
- **Natural Lock Screen shortcuts**: Flashlight and Camera respond to a tap or a `280ms` hold with spring bounce and haptic feedback; moving the finger cancels the action.
- **Charging Plug-In Haptic Ritual**: two-beat haptic pulse + Dynamic Island charging pill ripple.

### StandBy Mode (Landscape Charging)
- **3 swipeable screens** with dot indicator: *Stacked Duo*, *Analog Minimal*, and *Wide Digital*.
- **Horizontal widgets**: Calendar card with `MiniMonthView` and Status card with vector glyphs & battery ring.
- **True Red-Shift Night Mode**: hardware-layer monochrome deep-red `ColorMatrixColorFilter` converts clocks, icons, and album art in pitch darkness.

### Smart Protections (Always Active, Zero UI Clutter)
- **Pocket & Face-Down True Auto-Off**: `200ms` fade to pure black + full touch blocking via `dispatchTouchEvent`.
- **Raise-to-Bright tilt glance**: accelerometer tilt detection (`28°–115°`) smoothly brightens when picked up and dims when placed flat.
- **Call-Safe Auto-Suppressor**: pauses/closes AOD during carrier and VoIP calls via `AudioManager.getMode()`.
- **OLED burn-in shift** and **`15%` low-battery auto-shutoff**.

## Permissions Used
- **Notification Access (`NotificationListenerService`)**: renders notifications and Now Playing media controls.
- **Accessibility Service (optional)**: calibrates clock alignment on the system Lock Screen without root.
- **Camera / Flashlight**: powers the bottom-left Lock Screen torch shortcut.
- **Foreground Service**: keeps AOD monitoring responsive.

## Non-Root Notes
- No root is required (safe for banking apps and Play Integrity).
- On Honor MagicOS, disable the built-in system AOD once in system settings to avoid overlapping AOD layers.
- MagicOS AOD appearance is controlled by the system theme. This app uses the system default style and detected clock metrics, but cannot guarantee pixel-identical rendering across MagicOS versions.
- For reliable background launch, open **Settings → Search → App launch → AOD**, turn off **Manage automatically**, and enable **Auto-launch**, **Secondary launch**, and **Run in background**. Also keep AOD unlocked in Recents and allow unrestricted battery use.
- StandBy uses the activity's landscape mode when charging; the optional system DreamService depends on whether MagicOS exposes third-party screen savers on the device.
- The UI applies display-cutout and system-bar insets in both portrait and landscape, including gesture navigation.

## Building Locally
Requirements: JDK 17+, Android SDK Platform 36, Build Tools 36.0.0.

    ./build-apk.sh

Output APK is written to `build/app.apk`.
