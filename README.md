# CarPlay

An unofficial CarPlay receiver app for Android car stereos, made for **right-hand-drive cars** and **Autochips AC8257** stereos.
Your iPhone connects wirelessly or by cable. It can also run Android Auto.

> **Not an Apple product.** This app is not made, certified or endorsed by Apple. CarPlay is a trademark of Apple Inc.

It is based on [CarLink](https://github.com/F-e-n-y-x/CarLink) 1.1.1 by F-e-n-y-x. What is different:

- The CarPlay dock and controls sit on the **right** from the start. You can switch sides in Settings › Car.
- It **opens by itself** when the car starts and connects the last iPhone, also on stereos that sleep instead of switching off.
- **Calls stay in CarPlay.** While CarPlay runs, the stereo's own Bluetooth calls are disconnected from the iPhone.
- It signs in to CarPlay with **the stereo's own Apple chip**. No copied keys are included.

What has and hasn't been tested in a car is in [docs/TESTING.md](docs/TESTING.md).

## Before you install: can your stereo run it?

CarPlay only talks to devices with an Apple authentication chip. Many AC8257 stereos have one on the board. The app must be
able to reach it, so check first, from a computer on the same Wi-Fi:

1. On the stereo, open **Settings › System › About** and tap **Build number** 7 times. Then turn on **USB debugging** in Developer options.
2. On a Mac, install ADB and get the stereo's IP address from its Wi-Fi settings.
3. Run the check. It only reads, and changes nothing on the stereo:

```sh
brew install android-platform-tools
scripts/check-headunit.sh 192.168.1.50
```

The last lines say whether the chip is there and what to do next.

**No chip, or the app can't reach it?** This app then can't start CarPlay on that stereo. [Other ways](docs/ASSESSMENT.md#signing-in-to-carplay)
are listed in the assessment.

## Install

1. Download `CarPlay-X.Y.Z.apk` from [Releases](https://github.com/Usman9374/CarPlay/releases) onto the stereo and open it.
   Allow the install if Android asks. It installs next to CarLink and does not replace it.
2. **Turn the old CarLink off** (its app info › Disable or Force stop). Two apps answering the same iPhone get in each other's way.
3. Open CarPlay and follow the setup: driving side, phone, permissions, pairing.
4. If it says **CarPlay needs the Apple chip**, tap **Chip settings**, then **Allow access to the chip**. If the stereo asks to allow
   debugging, tick *Always* and tap OK.
5. If the stereo has its own auto-start list, allow CarPlay there.

To go back, uninstall CarPlay and turn CarLink on again. Nothing in the stereo's system is changed.

## If something is wrong

| What you see | What to do |
|---|---|
| CarPlay needs the Apple chip | Settings › Connection › Apple chip says why. |
| A call plays in the wrong place | Settings › Sound › Show advanced › **Keep calls in CarPlay** should be on. Some stereos can't do it: the log says "drop refused" or "unavailable". |
| It doesn't open with the car | Settings › Connection › **Start when the car turns on**, and the stereo's own auto-start list. |
| It doesn't connect | Turn off other CarPlay apps (CarLink, ZLink). Diagnostics names them. |
| Controls on the wrong side | Settings › Car › **Driving side**, then connect again. |

Still stuck? Diagnostics › **Share log**, then [open an issue](https://github.com/Usman9374/CarPlay/issues). More in
[troubleshooting](docs/TROUBLESHOOTING.md).

## For developers

[Assessment](docs/ASSESSMENT.md) · [Testing](docs/TESTING.md) · [Building](docs/BUILDING.md) · [Releasing](docs/RELEASING.md) ·
[Changelog](CHANGELOG.md) · [Architecture](docs/ARCHITECTURE.md) · [Engine changes](docs/VENDOR_CHANGES.md)

Every push is tested and built by [GitHub Actions](.github/workflows/android.yml); the APKs are on the run's page.
Documents from CarLink still use its name, and its internal package names (`com.carlink.*`) are kept so its fixes stay easy to bring over.

## License

[GNU AGPL v3.0](LICENSE), as CarLink. If you give someone the app, you must also offer them its source code.
Credits and the licenses of the parts are in [NOTICE.md](NOTICE.md).
