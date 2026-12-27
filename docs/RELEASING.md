# Releasing

1. Set `versionName` in `app/build.gradle.kts` (`major.minor.patch`; the version code follows from it) and add a `CHANGELOG.md` section.
2. Run the checks in [BUILDING.md](BUILDING.md), then `scripts/build-release.sh`. It refuses an APK with a key inside or with the wrong signature.
3. Tag `vX.Y.Z` and publish everything in `dist/`:
   `gh release create vX.Y.Z dist/* --title "CarPlay X.Y.Z" --notes-file notes.md`

Installed apps find the release by the tag and the names `CarPlay-X.Y.Z.apk` and `CarPlay-X.Y.Z-<cpu>.apk`, and install only what is signed with
the key pinned in `update/UpdateVerifier.kt`.

## The signing key

It is in `~/.carplay-signing/` on the maintainer's computer (`release.p12` and `password`), never in this repository.
**Back both files up somewhere private.** Android only updates an app with the same key: if it is lost, the app has to be uninstalled and set up again.

To let GitHub Actions sign the APKs, add these repository secrets (Settings › Secrets and variables › Actions). Without them its release APK is unsigned.

```sh
base64 -i ~/.carplay-signing/release.p12 | gh secret set ANDROID_KEYSTORE_BASE64
gh secret set ANDROID_KEYSTORE_PASSWORD < ~/.carplay-signing/password
gh secret set ANDROID_KEY_PASSWORD < ~/.carplay-signing/password
gh secret set ANDROID_KEY_ALIAS --body carplay
```
