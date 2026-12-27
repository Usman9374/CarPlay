# Notices

This app is distributed as a whole under the GNU Affero General Public License v3.0 ([LICENSE](LICENSE)).
It is a modified version of CarLink; the changes since 1.1.1 are in [CHANGELOG.md](CHANGELOG.md) and in this repository's history,
which contains CarLink's own. The unmodified starting point is the tag `baseline-carlink-1.1.1`.

| Part | Where | License |
|---|---|---|
| [CarLink](https://github.com/F-e-n-y-x/CarLink) by F-e-n-y-x and contributors | the app and `carlink-core` | AGPL-3.0 |
| [DiPlay](https://github.com/shihabal3amri/DiPlay) by shihabal3amri, based on [xcertplay](https://github.com/shilapi/xcertplay) by shilapi | `vendor/diplay` (CarPlay) | GPL-3.0, `vendor/diplay/LICENSE` |
| [DiAuto](https://github.com/shihabal3amri/DiAuto) by shihabal3amri, a fork of [Open Headunit](https://github.com/andreknieriem/open-headunit), based on Headunit Revived and [headunit](https://github.com/mikereidis/headunit) by Michael Reid | `vendor/diauto` (Android Auto) | AGPL-3.0, `vendor/diauto/LICENSE` |
| Geist and Inter fonts | `app/src/main/assets/licenses` | OFL-1.1 |

GPL v3 section 13 allows combining GPL-3.0 and AGPL-3.0 code; the combination is distributed under the AGPL-3.0.
The licenses of the other libraries are shown in the app under About.

**Facts, not code**, about the AC8257's Apple chip (its bus and addresses) and its quick-boot broadcast come from
[carplay-autochips-ac8257](https://github.com/ibii4466/carplay-autochips-ac8257), which builds on riazosama/headunit-carplay (both MIT).

The Android Auto engine contains the "Google-Android-Reference" certificate and key that Open Headunit publishes in its source.
No CarPlay certificate or key is included, and `scripts/check_no_keys.py` keeps it that way.

## Trademarks

CarPlay, iPhone and Apple are trademarks of Apple Inc. Android Auto is a trademark of Google LLC. This project is not affiliated with,
endorsed by or certified by either.
