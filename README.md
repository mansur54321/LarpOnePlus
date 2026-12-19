<div align="center">

<img src="docs/banner.png" alt="Larp OnePlus: LSPosed module for ColorOS 17">

**For OPlus devices on ColorOS 17: OnePlus, OPPO, realme**

[![Android 17](https://img.shields.io/badge/Android-17-3DDC84?logo=android&logoColor=white)](#requirements)
[![ColorOS 17](https://img.shields.io/badge/ColorOS-17.0-1F6FEB)](#requirements)
[![LSPosed](https://img.shields.io/badge/LSPosed-Zygisk-8A2BE2)](https://github.com/JingMatrix/LSPosed)
[![libxposed API](https://img.shields.io/badge/libxposed%20API-102-orange)](https://github.com/libxposed/api)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue)](LICENSE)
[![Release](https://img.shields.io/github/v/release/mansur54321/LarpOnePlus?include_prereleases)](https://github.com/mansur54321/LarpOnePlus/releases)

English · [Русский](README_ru.md)

</div>

Android 17 renamed OxygenOS to ColorOS, removed the calculator's "1+" easter egg, and kept a
voice-print animation in the Fluid Cloud capsule that plays the same loop no matter what you
listen to. Larp OnePlus fixes all three on any rooted ColorOS 17 device without touching system files.

## Features

### Real music spectrum in the Fluid Cloud capsule

<p align="center"><img src="docs/feature-island.png" alt="Stock capsule next to the module's capsule with a red and a yellow album cover"></p>

- Six bars driven by the audio that is actually playing, from deep bass (35 Hz) to cymbals (14 kHz).
- Bar colour follows the album art: the most saturated hue on the cover, lightened so it reads on the black capsule.
- Fast attack and soft release, so a kick drum hits right away and the bars don't flicker.
- Adjustable sensitivity and frame rate (15, 20 or 30 fps). At 30 fps it costs about 8 % of one CPU core over the stock animation.
- Runs only while the capsule is on screen, the screen is on and music is playing. Any error hands the capsule back to the stock animation.

### "1+ =" easter egg in the Calculator

<img src="docs/feature-calc.png" align="right" width="340" alt="Typing 1+ and pressing = shows the red Never Settle banner">

Type `1 + =` to get the red **Never Settle** banner.

Calculator 17.2.16 still ships the animation, but the check that triggers it was removed.
The module restores it, and hides the formula while the banner plays.

Once the banner settles, press any key: the formula comes back and the key works as usual.

<br clear="right">

### OxygenOS in Settings → About device

<img src="docs/feature-about.png" align="left" width="320" alt="About device card with the OxygenOS 17.0 wordmark, and the long-press fireworks">

The About device card looks as if OxygenOS 17 had shipped:

- the OxygenOS wordmark and **17.0** in place of ColorOS;
- the gradient orb recoloured to OnePlus red and blue;
- a long press plays the fireworks easter egg with the OxygenOS logo;
- the OS name on that page reads OxygenOS.

<br clear="left">

### Shuffled PIN keypad

The digits on the PIN screen move to new places every time it appears, so nobody can learn your
code by watching your fingers or from smudges on the glass. Each digit keeps its own button
action, so you always enter what you see. Off by default; turn it on in the module settings.

### Settings screen

Open the module from LSPosed to:
- turn each feature on or off;
- set spectrum sensitivity and frame rate.

The screen also lists the firmware versions the module was tested on and flags any app that has
been updated since. Changes apply without a reboot: the next time the capsule appears or the
page opens.

## Requirements

| | |
|---|---|
| Device | Any OPlus device (OnePlus, OPPO, realme) |
| Firmware | ColorOS / OxygenOS 17, Android 17 |
| Root | Any root with Zygisk (tested with KernelSU) |
| Framework | [LSPosed](https://github.com/JingMatrix/LSPosed) with libxposed API 101 or newer |

The calculator easter egg hooks the OnePlus Calculator (`com.oneplus.calculator`). The other two features work with the system apps every ColorOS 17 device has.

Developed and tested on `17.0.0.100(EX01)`. Other builds work as long as the internal names match; if one changes, the settings screen and the LSPosed log will say so.

Tested app versions:

| App | Package | Version |
|---|---|---|
| System UI | `com.android.systemui` | 17.99.02 |
| System UI plugin (Fluid Cloud) | `com.oplus.systemui.plugins` | 17.000.002 |
| Calculator | `com.oneplus.calculator` | 17.2.16 |
| Settings | `com.android.settings` | 17.0.0 |

## Installation

1. Download the APK from [Releases](https://github.com/mansur54321/LarpOnePlus/releases) and install it.
   If App Clone or a second space is set up, install it for the main user only:
   ```sh
   adb install -r --user 0 larp-oneplus.apk
   ```
2. In LSPosed, enable **Larp OnePlus**. The scope is filled in automatically: System UI, Calculator, Settings.
3. Reboot, or just restart System UI and the two apps.

> [!NOTE]
> ColorOS 17 shows music as a compact chip (cover and progress ring) by default.
> Tap it to expand the capsule; that's where the spectrum lives.

## Build

No Gradle. You need:
- Android SDK with `build-tools/36.0.0` and `platforms/android-36`;
- JDK 21.

```sh
./build.sh   # javac → d8 → aapt2 → zipalign → apksigner
# → out/larp-oneplus.apk
```

The APK is signed with your local debug keystore (`~/.android/debug.keystore`).

## Troubleshooting

- **Logs:** LSPosed → Logs, filter by `LarpOnePlus`. A line with `UNTESTED` means a system app was updated past the tested version.
- **Spectrum state:**
  ```sh
  adb shell am broadcast -a com.sus.larponeplus.VIZ
  ```
  This writes the spectrum state to the LSPosed log: views, levels, colour and audio capture.
- **Stock bars in the capsule** mean the audio capture failed or an error occurred. The module falls back to stock on purpose; the reason is in the log.

## Disclaimer

This is a personal fan project. It is not affiliated with or endorsed by OnePlus or OPPO.
OnePlus, OxygenOS and ColorOS are trademarks of their respective owners. The module ships no
OnePlus artwork: every logo and animation it shows is already on the device. Hooking system
processes carries some risk: keep a way to disable LSPosed modules, such as safe mode or
recovery.

## License

[GPL-3.0](LICENSE). The jars in `libs/` are [libxposed](https://github.com/libxposed) `api`, `service` and `interface` 102.0.0, Apache-2.0.
