# AntennaPod Personal changelog

## 0.1.0-alpha1 (in progress)

Based on AntennaPod 3.13.0.

### Milestone 1: Saved and foreground downloads

- Saved: a library state independent of downloads, favorites, queue and played state. Stored in its own table, so feed refreshes, audio deletion and other episode writes cannot change it.
- Importing a database from official AntennaPod adds every previously downloaded episode to Saved, including episodes whose audio file is missing, and records their original download state.
- Downloads started by the user, singly or through multi-select, save the episode first. Automatic downloads do not.
- New podcast setting "Add to Saved" for new episodes, also available as the global default.
- User-started downloads and manual refreshes run as a foreground service while the app is open.
- Failed downloads and refreshes record network and power-management diagnostics in the download log.
- Saved episodes keep previewed podcasts from being cleaned up, and are not deleted when they leave a local folder.

### Milestone 0: baseline

- Separate application ID `io.github.jteltringham.antennapod` and label "AntennaPod Personal"; installs alongside official AntennaPod.
- CI build of the free variant with an application ID check, manifest audit, unit tests, lint, and an emulator check next to official AntennaPod.
