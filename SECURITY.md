# Security policy

How to report a security problem in the app, and what is known and intended about the app's
security.

## Supported versions

Only the latest release on [GitHub Releases](https://github.com/Usman9374/CarPlay/releases/latest)
gets fixes. The in-app updater offers new releases to installed copies.

## Reporting a vulnerability

Please do not open a public issue for a security problem. Report it privately through GitHub:
**Security › Report a vulnerability** on this repository
([direct link](https://github.com/Usman9374/CarPlay/security/advisories/new)). If that is not
available, open an issue that asks for a private contact, without any details.

Include the app's version, the device and Android version, what an attacker can do and the
steps to reproduce. Do not include Wi-Fi or hotspot passwords or other personal data.

This is a volunteer project: reports are answered as time allows, and fixes ship as a new
release.

## Known and intended

- **No CarPlay key is included.** CarPlay signs in with the Apple chip on the stereo's board. An APK of this project that contains a
  CarPlay certificate or key is not an official build; `scripts/check_no_keys.py app.apk` checks one.
- **Access to that chip** is asked for only when you tap *Allow access to the chip*, and again by itself after a restart if you allowed it
  once. It makes the app the owner of `/dev/i2c-6` until the stereo restarts. On firmware whose ADB can be root, it is switched to root for that command
  and back. Turning on ADB over network lets other devices on the same network ask for debugging, so accept only your own.
- **Updates are verified before they are installed.** The updater only runs in the release
  package `io.github.usman9374.carplay` signed with this project's key, and installs a download only when its
  SHA-256 matches the one GitHub gives for the file (or the release's `.sha256` file), it is `io.github.usman9374.carplay` with a higher version,
  and its only signer is the pinned certificate
  ([docs/RELEASING.md](docs/RELEASING.md)). A way
  around any of these checks is a vulnerability.
- **The release signing key** exists only on the maintainer's computer. Its certificate SHA-256
  is `6E:54:3D:B7:80:50:B8:D5:12:B3:27:3B:2E:60:51:AA:19:2B:1E:E4:E7:FA:3D:F7:92:76:34:25:DF:1C:0C:72`.
  An APK signed with another key is not an official build.
- **The connection log** hides phone addresses, but it describes your devices and networks. Look
  through it before you post it publicly.
- **Report on GitHub posts in public.** The button opens a new issue on this public repository
  with a log excerpt, the device and the phone's name filled in. Anyone can read a submitted
  issue. The app removes hardware addresses and Wi-Fi or hotspot passwords before the browser
  opens, and nothing is sent until you tap Submit; edit out anything else you do not want to
  publish.
