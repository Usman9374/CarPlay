# Assessment

What was found before changing CarLink 1.1.1, what was changed because of it, and what is still open.
**Confirmed** means seen in code or a document; **likely** means it fits the evidence and needs a car to prove.

## The two starting points are different apps

- The working APK, `CarLink-1.0.18.apk`, is built from [CarLink](https://github.com/F-e-n-y-x/CarLink) (AGPL-3.0): about 20 MB, its own CarPlay
  implementation, wireless and cable. This repository is based on its next versions, up to 1.1.1.
- [carplay-autochips-ac8257](https://github.com/ibii4466/carplay-autochips-ac8257) (MIT) is a 25 KB screen for the CarPlay that the stereo's
  firmware already contains. Cable only; needs Android 9 and ADB as root. It served as documentation of the hardware.
- [572787871/diplay](https://github.com/572787871/diplay) is an old copy of the CarPlay engine CarLink already contains: 0 commits ahead and
  1,934 behind the version used here (2026-12-27). Nothing was taken from it.

## Problems and causes

| Problem | Cause | Certainty | Change |
|---|---|---|---|
| Left-hand-drive layout | The iPhone draws the layout from the `rightHandDrive` flag in the receiver's AirPlay info (`AirPlayInfoPlist`). CarLink has the setting, defaulting to left | Confirmed | Right is the default, setup asks, the choice is kept |
| Doesn't open with the car | "Start when the car turns on" is off by default | Confirmed | On by default |
| | The AC8257 sleeps at ignition off and announces the wake with `autochips.intent.action.QB_POWERON`. Android 8+ gives such a broadcast to no manifest receiver of an app targeting 26+, and CarLink had only that | Confirmed from Android's rules and the MIT project's notes; delivery in the car untested | `CarStartService`, a quiet foreground service, listens at runtime. Autochips only |
| Doesn't connect by itself after a stop | A 60 s cooldown after a session uses a clock that stops while the stereo sleeps, so the last drive looks recent. Only FYT and Joying units reset it | Confirmed in code | Every wake resets it (`CarStart.onWake`) |
| Calls need CarPlay picked again | The iPhone is also connected to the stereo's own hands-free, and iOS sends the call there. CarLink dropped that link on FYT units only | Likely | "Keep calls in CarPlay" (`CarCallLinkDrop`), on by default on Autochips |
| A dropped Bluetooth link can stay down after a crash | The engine's restore runs only on BYD cars | Confirmed in code | Restored at every app start |
| Unreliable connecting | On an AC8257 with CarLink 1.0.18 the iPhone's CarPlay Bluetooth channel was refused twice ([CarLink #156](https://github.com/F-e-n-y-x/CarLink/issues/156)); another app on the stereo may hold it | Same chip, unproven here | Diagnostics and setup now also name CarLink itself as a competing app. Retry timing is unchanged: there is no evidence it is wrong |
| Scaling | 1.1.1 already sizes the picture from the real screen and the video chip's reported limits, and keeps 1024x600 at full size | Confirmed in code and its tests | None. Interface size is in Settings › Display |

## Signing in to CarPlay

An iPhone starts CarPlay only with a device that signs with an Apple-issued identity. CarLink's published APKs contain a private key
recovered from another manufacturer's firmware; its source does not, and neither does this project. That key belongs to someone else, can be
revoked by Apple at any time, and is not used here in any form.

This app signs with the Apple chip on the stereo's own board. In order of preference:

1. **The chip, directly.** Linux I2C, `/dev/i2c-6`, address 0x10 or 0x11 on tested AC8257 units. Works if the file's permissions allow it.
2. **The chip, with permission.** Settings › Connection › Apple chip › *Allow access*. The stereo's own ADB makes this app the owner of that one
   file. Firmware whose ADB is not root is switched to root for that command and back. Repeated by itself after a restart.
   Works only on debuggable firmware, and SELinux must allow it (the MIT project reports it permissive on these units).
3. **A small signing helper on the stereo**, for firmware where the stock CarPlay service holds the chip. The engine can use one
   (`MfiTarget.REMOTE`). **Not built:** nothing yet shows it is needed.
4. **An Apple chip on a CH341 USB adapter.** The engine supports it (`MfiTarget.USB_CH341`). Needs hardware from a licensed source. Not offered in Settings.
5. **The firmware's own CarPlay** with the MIT project above: the same chip, cable only.

`scripts/check-headunit.sh` tells which of these applies to a stereo.

## Audit

Reviewed: start-up, receivers and services, the session manager's retries, call audio, the Bluetooth link drop, settings, the updater and
the exported components. Beyond the table above:

- **Updates** pointed at CarLink's releases, whose signature this app can't accept. They now point here, pinned to this project's key.
- **Exported components** are the launcher, the USB and voice entry points and the wake receiver. A forged wake only opens the app.
- **Retries** are bounded: four wireless recoveries, 10 s apart, then the app waits for a tap.
- **Call audio** returns the audio mode to normal at the end of each call (`AndroidMediaSink.restoreAudioMode`), also after a failed microphone start.
- **Not taken over:** CarLink's unreleased changes after 1.1.1 (30 commits on 2026-12-27), which its author hasn't released yet.
