# Examelon app icons

Every launcher, store and system icon for Android and iOS, generated from the Examelon mark (cream chameleon on Examelon green `#1E7B4F`).

## Android

Copy `android/app/src/main/res/` into your Android module's `res` folder (in a Kotlin Multiplatform project: `composeApp/src/androidMain/res/`). It merges with what is there and replaces the default launcher icons.

| File | What it is |
| --- | --- |
| `mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml` | Adaptive icon (Android 8+): green background, vector foreground, monochrome layer for themed icons (Android 13+) |
| `drawable/ic_launcher_foreground.xml` | Foreground vector, 108×108 dp, mark inside the 66 dp safe zone |
| `drawable/ic_launcher_monochrome.xml` | Single-color layer the system tints for themed icons |
| `values/ic_launcher_background.xml` | `ic_launcher_background` color `#1E7B4F` |
| `mipmap-mdpi … xxxhdpi/ic_launcher.png` | Legacy square icon for Android 7 and older: 48, 72, 96, 144, 192 px |
| `mipmap-mdpi … xxxhdpi/ic_launcher_round.png` | Legacy round icon: 48, 72, 96, 144, 192 px |
| `drawable/ic_stat_examelon.xml` | Notification small icon (24 dp, white silhouette) |

Also included:

- `play-store/ic_launcher-playstore.png`: 512×512 for the Google Play listing (full square, no transparency; Play applies the rounded mask).
- `notification-icon-png/drawable-*/ic_stat_examelon.png`: PNG notification icons (24, 36, 48, 72, 96 px) if you prefer bitmaps to the vector. Use one or the other, not both.
- `adaptive-layers-png/`: the foreground, background and monochrome layers as 432×432 PNGs, for tools that want bitmaps.

In `AndroidManifest.xml`:

```xml
<application
    android:icon="@mipmap/ic_launcher"
    android:roundIcon="@mipmap/ic_launcher_round" … >
```

Notifications: `setSmallIcon(R.drawable.ic_stat_examelon)` and `setColor(0xFF1E7B4F.toInt())`. The Android 12+ splash screen uses the adaptive icon automatically; set `windowSplashScreenBackground` to `#F7F6F1` (light) and `#0F1714` (dark).

## iOS

**Recommended (Xcode 15 and later):** drag `ios/AppIcon.appiconset` into `Assets.xcassets`, replacing the existing AppIcon. It is a single-size set with the three appearances:

| File | Appearance | Notes |
| --- | --- | --- |
| `AppIcon-1024.png` | Any (light) | Opaque, no alpha channel, as the App Store requires |
| `AppIcon-1024-dark.png` | Dark | Transparent background so the system's dark background shows through |
| `AppIcon-1024-tinted.png` | Tinted | Grayscale on black; iOS colors it with the user's tint |

**Every size, explicitly:** `ios/AppIcon-AllSizes.appiconset` holds each legacy size with its own `Contents.json`, for older Xcode versions or anywhere you need a specific size:

| Use | pt | px |
| --- | --- | --- |
| iPhone notification | 20 | 40, 60 |
| iPhone settings | 29 | 58, 87 |
| iPhone spotlight | 40 | 80, 120 |
| iPhone app | 60 | 120, 180 |
| iPad notification | 20 | 20, 40 |
| iPad settings | 29 | 29, 58 |
| iPad spotlight | 40 | 40, 80 |
| iPad app | 76 | 76, 152 |
| iPad Pro app | 83.5 | 167 |
| App Store | 1024 | 1024 |

**Liquid Glass (Icon Composer, Xcode 26 and later):** `ios/IconComposer-layers/` has the mark split into full-canvas (1024×1024) SVG layers: `1-body.svg`, `2-eye.svg`, `3-smile.svg`, plus `mono-mark.svg`. In Icon Composer, set the background to the solid color `#1E7B4F`, drag in the three layers, put each in its own group (glass settings apply per group), and keep the eye and smile flat or lightly glassed so the face stays crisp. Save the `.icon` file into your project and set it as the app icon.

## Colors

- Examelon green `#1E7B4F` (background)
- Cream `#F7F6F1` (chameleon)
- Ink `#14231C` (pupil)
- Dark-mode green `#4CC38A` (dark iOS icon)
