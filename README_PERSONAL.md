# AntennaPod Personal

A personal fork of [AntennaPod](https://github.com/AntennaPod/AntennaPod) that reorganises the app around two lists:

- **What's New**: newly released episodes, newest first.
- **Saved**: a personal library of episodes deliberately kept, whether or not their audio is on the phone.

Downloading becomes a storage operation only. The fork also aims to make feed refreshes and downloads recover automatically from intermittent network failures.

It installs alongside the official app (application ID `io.github.jteltringham.antennapod`) and is not affiliated with the AntennaPod project. Please report problems with this fork here, not upstream.

## Status

- Milestone 0 (baseline): separate application identity and CI build. Done.
- Milestone 1 (Saved and foreground downloads): database, import conversion, download behaviour and diagnostics. Done.
- Milestone 2 (interface): Home with What's New and Saved, Save actions, row indicators, simpler navigation. In progress.

## Documents

- [BUILD.md](BUILD.md): upstream baseline, application identity, CI, signing and installation.
- [ARCHITECTURE.md](ARCHITECTURE.md): how the fork changes upstream, and what was checked.
- [MIGRATION.md](MIGRATION.md): moving a library from official AntennaPod.
- [CHANGELOG_PERSONAL.md](CHANGELOG_PERSONAL.md): changes per release.
- [TEST_REPORT.md](TEST_REPORT.md): what CI verified, and what is not verified yet.

## License

AntennaPod is licensed under the GNU General Public License v3.0; so is this fork. See [LICENSE](LICENSE).
