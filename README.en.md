<div align="center">

<img src="docs/banner.svg" alt="SmoothOrigin" width="100%" />

**Smooth app open and close on OriginOS 6, stock animations untouched**

[Tiếng Việt](README.md) · 🌐 **English** · [简体中文](README.zh.md) · [Русский](README.ru.md)

</div>

SmoothOrigin is an LSPosed module (libxposed API 102) for vivo / iQOO phones on OriginOS 6. The animations keep their stock look, bounce and blur. The module only removes what makes the system miss frames. It also makes the volume keys answer sooner.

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

Six more causes showed up in later recordings of 60 to 90 seconds, with the first parts already running:

- **Invisible dimming.** To save power, OriginOS dims the screen a little inside apps and raises it again on the home screen. When you come in from bright sun, the screen gets darker just as slowly. Each time, that is 1200 to about 1700 tiny steps in 10 seconds or more, one for every frame, and takes almost one CPU core.
- **Answers from the small cores.** While an app opens or closes, the home screen keeps asking the system for something and stands still until the answer is there: 55 ms in all for every closed app. About half of the answers come from the small cores, where they take almost twice as long.
- **Touches take a detour.** As soon as an accessibility app may touch the screen for you, every touch goes over the main thread of the system. In some recordings, 1 in 30 touches came more than 4 ms late, 29.5 ms at worst.
- **Working out the windows again and again.** When an accessibility app may read the screen, the system works out the place of every window about 100 times a second while something moves, and locks the window manager each time. That app hears little before the windows stand still.
- **Debug lines.** vivo's additions to Android write almost 1500 log lines a second while the home screen moves, even on the thread that draws.
- **Audio permission checks while closing apps.** Each time you swipe an app away, Android checks again which of all the apps on the phone may record or change the sound, although nothing about that has changed. While closing over 20 apps in a row, this ran 50 times in 18 seconds and took the CPU away from the animation.

Slow volume keys are a separate matter: at every press, Android waits 150 ms on purpose, in case the power key follows for a screenshot. Only then does the volume change and its bar appear. The threads that bring up the bar also get priority only once it is there.

## How it works

The module only runs inside `system_server` and leaves the home screen (`com.bbk.launcher2`) alone, so it stays clear of modules that change the animations there. Each part works on its own: if a phone lacks one, the others still run, and the app shows the state of each part.

| Part | How |
| :-- | :-- |
| Composing on the big cores | vivo's own function `JniUtils.setThreadAffinity`. OriginOS uses it too, but only for split screen |
| Display output on the big cores | The switch `/sys/rsc/rsc_boost`, already present in vivo's kernel |
| Open and close effects go first | `RTUtils.setThreadRT` with exactly the values OriginOS uses when an app opens, from the first touch to the end of the animation. The window management threads it waits for get priority as well |
| Answers on the big cores | The same switch `/sys/rsc/rsc_boost`, for the threads of the system that answer. It only matters while the one who asks has priority, like the home screen during an animation |
| No wait for a stopped service | Requests return at once, as they do in apps that are not allowed to use the service. It is no longer told that an app pauses or resumes either |
| No background statistics | Removes `LooperStats`. Battery statistics per app are not affected |
| Lighter slow dimming | Joins steps of up to 0.1 seconds into one, both for power-saving dimming and when the screen slowly darkens from bright light. The time and the final brightness stay the same. The brightness slider and brightening work as before |
| Apps draw on the big cores | The same function `JniUtils.setThreadAffinity`, for the open app and the keyboard. Heavy apps were on the big cores already and change little. The home screen stays there even behind an app |
| Touches go straight to the app | Removes the touch filter that `AccessibilityManagerService` sets up when an accessibility app may touch the screen. It comes back when that app performs a touch, and stays for another 10 seconds. TalkBack and magnification work as before |
| Less work about windows | Gives `AccessibilityWindowsPopulator` breaks of 0.1 seconds while windows move. Whoever asks still gets the newest places at once. No breaks while the screen is magnified |
| No debug lines from vivo | Turns on `persist.log.vlog.filter`, a filter that the log library of OriginOS already has, sets `log.tag.HWUI` to `I` and `log.tag.HWComposer` to `W`. Errors from apps and from Android are still logged |
| Volume keys answer sooner | Shortens the wait in `KeyCombinationManager`: none for volume up, 50 ms for volume down. From the press on, the threads that bring up the volume bar get priority through the same function OriginOS uses once the bar is there |
| Closing apps costs less | Wraps `AudioService.mCacheWatcher` so other changes wait at least 5 seconds between audio permission checks. When you change a permission or install an app, Android still updates at once |

The third and fifth parts only work while the service `vivo-vperf-hal-1-0` is off. If it is running, the app says "Resting, vivo's service takes care of it". The ninth and tenth parts only work while an accessibility app needs them. Without one, the app says "Resting, starts by itself when an accessibility app needs it".

When the app is started, an intro of about 4 seconds plays: the icon draws itself and then shrinks into the status card. Tap the screen to skip it.

## Results

Measured on a V2352A with Android's own counters during normal use:

| | Without the module | With the module |
| :-- | --: | --: |
| Missed frames, whole system | 7.25% of 358,332 frames | 2.49% of 105,846 frames |
| Late frames, home screen | 14.3% of 14,534 frames | 8.5% of 25,161 frames |
| Time to draw a frame in a light app (median) | 15.6 ms | 11.3 ms |

The first two rows were measured with version 3.2.0, the last one with version 3.3.0 in 60-second recordings. The phone was not used in exactly the same way before and after, so take these numbers as a rough guide.

From version 3.5.1 to 3.6.1, the time from the swipe that closes an app to the first frame went down from 41 to 33 ms (median of 5 and 15 closed apps). Later versions have not been measured enough yet.

From the press of volume up until the bar starts to appear, it takes 276 ms on average with version 3.6.3 (5 presses) and 92 ms with version 3.6.4 (8 presses). For volume down it is 250 and 145 ms (2 presses each). The phone was less busy when version 3.6.4 was measured, so part of the difference may come from that.

In version 3.6.5, the two main changes passed simulation tests: dimming from 700 to 602 nit dropped from 1728 to 125 steps, and closing 22 apps dropped from 73 to 5 permission checks. Real-phone frame improvements for version 3.6.5 have not been measured yet.

## Installation

1. Install [Thermal Killer](https://github.com/huyzxr/vivo-iqoo-thermal-killer/releases/latest) in your root manager and leave its first switch on.
2. Install the APK.
3. In LSPosed, enable **SmoothOrigin** with the scope **System Framework**.
4. Do one soft reboot.
5. Open SmoothOrigin: the status must say **Active**.

When there is a new release on GitHub, the app shows a card for it. Tap the card to open the download page.

The app has no switch. To turn it off, disable the module in LSPosed and do a soft reboot. One exception: the part that sends frames to the display only goes back to normal after a full reboot. vivo's log filter stays on, which does no harm. To get the lines back, run `setprop persist.log.vlog.filter 0` as root.

## Limits

- OriginOS 6 only. If a phone lacks one of vivo's functions, that part says "Not possible on this phone" and the others still run.
- Chips without small CPU cores, such as the Snapdragon 8 Elite: the parts for composing and for drawing apps stay off, so that the work is not squeezed onto 2 cores. Not tried on such chips yet.
- Accessibility apps hear about a new window up to about 0.1 seconds later. The first touch of an app that taps for you may also come a little later after a rest.
- When you take a screenshot and press volume down first and the power key more than 50 ms later, the screenshot is still taken, but the volume goes down one step and the volume bar may be in the picture. Pressing the power key together with volume up may also raise the volume one step.
- Once, while apps were switched very quickly, the system's message queue filled up for a moment and Google Play Services crashed. It is not clear yet whether the module has anything to do with it.
- The effect on battery and temperature has not been measured.

## Build it yourself

```bash
./build.sh
```

Needs the Android SDK (build-tools 36.0.0, platforms 28 and 36), `aapt2`, Java 17 or newer and Python 3.

## Author

[@huyzxr](https://github.com/huyzxr) · [MIT License](LICENSE)
