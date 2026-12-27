# CarPlay

One Android app for car stereos: an iPhone gets CarPlay (DiPlay engine, `vendor/diplay`), an Android phone gets Android Auto (DiAuto
engine, `vendor/diauto`, `:aa` process). Based on CarLink 1.1.1; its internal names (`com.carlink.*`, `carlink_*`) are kept on purpose.

Read [docs/ASSESSMENT.md](docs/ASSESSMENT.md) first, then [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

- **Never add a CarPlay key or certificate**, to the repository or to an APK, or a way to take one from another app. CarPlay signs in with the
  stereo's own Apple chip. `scripts/check_no_keys.py` must pass.
- Settings live in `app/.../ui/settings` and reach the engines through `UnifiedSettings` and `CarPlaySettings`, never through an engine's screens.
- English is the source for texts: new strings go in `values/` with the `carlink_` prefix.
- Change engine code only through small hooks marked `// CarPlay` (CarLink's are `// CarLink`), each with a row in `docs/VENDOR_CHANGES.md`.
- `connection/SessionManager` is the only place that runs sessions; read its rules before touching a retry or an automatic start.
- Release builds run R8: reflection, JNI or a class loaded by name needs a keep rule.
- Connection, call and microphone changes can't be proven on the emulator. Say so, and add the check to `docs/TESTING.md`.

Build and test: [docs/BUILDING.md](docs/BUILDING.md).
