<div align="center">

<img src="docs/banner.svg" alt="SmoothOrigin" width="100%" />

**Smooth app open and close on OriginOS 6, stock animations untouched**

[Tiếng Việt](README.md) · 🌐 **English** · [简体中文](README.zh.md) · [Русский](README.ru.md)

</div>

SmoothOrigin is an LSPosed module (libxposed API 102) for vivo / iQOO phones on OriginOS 6. The animations keep their stock look, bounce and blur. The module only removes what makes the system miss frames.

> **OriginOS 6 (Android 16) only.** So far it has only run on an iQOO Z9 Turbo (V2352A). It has not been tried on OriginOS 5 or 7.

> **[Thermal Killer](https://github.com/huyzxr/vivo-iqoo-thermal-killer/releases/latest) is required for the smoothest result.** This root module stops vivo's thermal services, which lower the clocks of a warm phone. The phone may get hotter and use more battery. Without it, the app shows a download button and the parts of SmoothOrigin still run.

## Why it stutters

The numbers below come from one 46.5-second recording on an iQOO Z9 Turbo (V2352A) with OriginOS 6, opening and closing 6 apps in a row without SmoothOrigin. On this phone, another module that removes thermal limits has switched off vivo's boost service.

- **Frames are composed on the small CPU cores.** Two SurfaceFlinger threads compose every frame. A 144 Hz display needs a frame every 6.9 ms; on the small cores, frames that need the GPU come too late:

  | Time to compose one frame (median) | Both threads on small cores | Both threads on big cores |
  | :-- | --: | --: |
  | Frames that need the GPU | 12.0 ms | 4.7 ms |
  | Frames that do not | 5.2 ms | 1.9 ms |

- **The display service runs there too.** SurfaceFlinger waits for it in every frame: 2.6 ms on the small cores, 1.3 ms on the big ones.
- **Closing an app gets no priority.** When an app opens, OriginOS lets the home screen's drawing thread run ahead of the others. When an app closes, it relies on the boost service. With that service off, the drawing thread has to queue: 85 of 535 ms on average, 255 of 884 ms at worst.
- **Waiting for a service that is off.** Every boost request still searches for that service, more than 2000 times in the recording. This takes about half of the time the system spends on the app launch step.
- **Android's background statistics.** The system times every internal message, and its threads have to wait for one shared lock, more than 1200 times.
- **Invisible dimming.** After each switch between the home screen and an app, OriginOS adjusts the brightness in small steps for about 10 seconds. It wakes the display side of the system for every frame, although most frames change nothing.

## How it works

The module only runs inside `system_server` and leaves the home screen (`com.bbk.launcher2`) alone, so it stays clear of modules that change the animations there. Each part works on its own: if a phone lacks one, the others still run, and the app shows the state of each part.

| Part | How |
| :-- | :-- |
| Composing on the big cores | vivo's own function `JniUtils.setThreadAffinity`. OriginOS uses it too, but only for split screen |
| Display output on the big cores | The switch `/sys/rsc/rsc_boost`, already present in vivo's kernel |
| Open and close effects go first | `RTUtils.setThreadRT` with exactly the values OriginOS uses when an app opens, from the first touch to the end of the animation |
| No wait for a stopped service | Requests return at once, as they do in apps that are not allowed to use the service |
| No background statistics | Removes `LooperStats`. Battery statistics per app are not affected |
| Lighter slow dimming | Sleeps until the next step. The final brightness and the number of steps stay the same |
| Apps draw on the big cores | The same function `JniUtils.setThreadAffinity`, for the open app and the keyboard. Heavy apps were on the big cores already and change little |

The third and fourth parts only work while the service `vivo-vperf-hal-1-0` is off. If it is running, the app says "Resting, vivo's service takes care of it".

## Results

Measured on a V2352A with Android's own counters during normal use:

| | Without the module | With the module |
| :-- | --: | --: |
| Missed frames, whole system | 7.25% of 358,332 frames | 2.49% of 105,846 frames |
| Late frames, home screen | 14.3% of 14,534 frames | 8.5% of 25,161 frames |
| Time to draw a frame in a light app (median) | 15.6 ms | 11.3 ms |

The first two rows were measured with version 3.2.0, the last one with version 3.3.0 in 60-second recordings. The phone was not used in exactly the same way before and after, so take these numbers as a rough guide.

## Installation

1. Install [Thermal Killer](https://github.com/huyzxr/vivo-iqoo-thermal-killer/releases/latest) in your root manager and leave its first switch on.
2. Install the APK.
3. In LSPosed, enable **SmoothOrigin** with the scope **System Framework**.
4. Do one soft reboot.
5. Open SmoothOrigin: the status must say **Active**.

When there is a new release on GitHub, the app shows a card for it. Tap the card to open the download page.

The app has no switch. To turn it off, disable the module in LSPosed and do a soft reboot. One exception: the part that sends frames to the display only goes back to normal after a full reboot.

## Limits

- OriginOS 6 only. If a phone lacks one of vivo's functions, that part says "Not possible on this phone" and the others still run.
- Chips without small CPU cores, such as the Snapdragon 8 Elite: the parts for composing and for drawing apps stay off, so that the work is not squeezed onto 2 cores. Not tried on such chips yet.
- Once, while apps were switched very quickly, the system's message queue filled up for a moment and Google Play Services crashed. It is not clear yet whether the module has anything to do with it.
- The effect on battery and temperature has not been measured.

## Build it yourself

```bash
./build.sh
```

Needs the Android SDK (build-tools 36.0.0, platforms 28 and 36), `aapt2`, Java 17 or newer and Python 3.

## Author

[@huyzxr](https://github.com/huyzxr) · [MIT License](LICENSE)
