# Building and testing

**Without a computer set up for it:** push to GitHub, open the run under *Actions*, and download the APK under *Artifacts*.

## On a Mac

JDK 25, and an Android SDK with platforms 36 and 37.1, build-tools 35 and 36, CMake 3.22.1 and NDKs `28.2.13676358` and `29.0.14206865`
(`.github/actions/android/action.yml` has the exact list). About 12 GB with the build's own files.

```sh
export JAVA_HOME=$(brew --prefix openjdk@25)/libexec/openjdk.jdk/Contents/Home
export ANDROID_HOME=~/Library/Android/sdk

python3 scripts/check_no_keys.py
python3 scripts/resource_collisions.py --check
./gradlew --parallel --max-workers=4 --continue :app:testDebugUnitTest :carlink-core:testDebugUnitTest \
  :androidauto:testGithubDebugUnitTest :carplay-shared:testDebugUnitTest :carplay-common:testDebugUnitTest
./gradlew :app:lintDebug :carlink-core:lintDebug
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug, installs next to the release
scripts/build-release.sh              # dist/, signed (docs/RELEASING.md)
```

`SmoothVideoHostLifecycleTest` depends on timing and sometimes fails on a busy computer; run it again by itself.

On the emulator CarPlay can't connect: it has no Bluetooth, no Wi-Fi Direct and no Apple chip. Use it for screens and settings. An
AC8257-like one is Android 9 (`system-images/android-28/default/arm64-v8a`) at 1024x600, 160 dpi, built with `-Pcarlink.emulatorAbi=true`.

DiPlay's build hook for local authentication files (`DIPLAY_AUTH_ASSETS_DIR`) still exists. This project neither uses nor supplies such
files, and the release script refuses an APK that contains any.
