# Contributing

Bug reports and ideas are welcome in the [issues](https://github.com/Usman9374/CarPlay/issues). For code:

- Read [CLAUDE.md](CLAUDE.md) for the rules the code follows and [docs/BUILDING.md](docs/BUILDING.md) for the tools and commands.
  GitHub Actions runs the same tests on every push.
- Never add a CarPlay key or certificate.
- UI text goes into string resources prefixed `carlink_`, never hard-coded. Check a changed screen at 1024x600, 160 dpi.
- Connection, call and microphone changes need a real stereo. Say what you tested, on which stereo and phone, and what you could not.

## Changing the engines

`vendor/diplay` (CarPlay, DiPlay) and `vendor/diauto` (Android Auto, DiAuto) were imported as
**git subtrees** of the upstream projects, kept with their history so upstream fixes can be pulled
in. DiAuto is still updated with `git subtree pull`. DiPlay is not: a history rewrite upstream
cost the subtree its merge base, so DiPlay is updated by applying the upstream diff since the
recorded upstream commit (`git fetch https://github.com/shihabal3amri/DiPlay main`,
`git diff --binary <recorded> FETCH_HEAD > p.patch`, `git apply -3 --directory=vendor/diplay p.patch`;
details in [docs/VENDOR_CHANGES.md](docs/VENDOR_CHANGES.md)).

- Prefer a host hook (`CarPlayHostIntegration`, DiAuto's `HostIntegration`) or a change in
  `carlink-core` over editing engine logic.
- When an engine edit is unavoidable, keep it small and mark it with a `// CarLink` comment (new
  files say so in their header).
- Add a row to [docs/VENDOR_CHANGES.md](docs/VENDOR_CHANGES.md) for every edit: every edit needs
  a row, every row an edit. The audit commands are at the top of that file.
- Do not update an engine (`git subtree pull`, or the DiPlay patch above) in a feature change; engine updates are their own pull request,
  followed by `python3 scripts/resource_collisions.py` and the full test run.

## Commits and pull requests

- Small commits, each building and passing the tests.
- An imperative subject line ("Show the update popup and About > Updates"), and a body that
  explains why the change is needed, not only what it does.
- Never commit signing keys or CarPlay authentication files (`*.jks`, `*.keystore`, `*.pk8`,
  `*.p7b`; `.gitignore` blocks them, but check `git status`).
- Update the docs that describe what you changed: the [user guide](docs/USER_GUIDE.md),
  [troubleshooting](docs/TROUBLESHOOTING.md), [CHANGELOG.md](CHANGELOG.md) for anything a driver
  notices.

## License

CarLink is licensed under the [GNU AGPL v3.0](LICENSE). By contributing you agree that your
contribution is distributed under the same license. The engines keep their own licenses (DiPlay
GPL-3.0, DiAuto AGPL-3.0).
