# AntennaPod Personal changelog

## 0.1.0-alpha1 (in progress)

Based on AntennaPod 3.13.0.

### Milestone 2: interface (in progress)

- Home has two tabs, What's New and Saved, and remembers the last one.
- What's New lists new episodes, newest first, from a chosen period (7, 14, 30 or 90 days, or any time; 30 by default). "Mark older as reviewed" clears the new mark from older episodes; nothing is deleted.
- Saved lists saved episodes, most recently saved first. Sort by date saved, publication date, podcast or duration; filter to unplayed, in progress or offline.
- Save and Remove from Saved in the episode menu, multi-select and swipe actions (default in What's New: swipe right to save, left to dismiss). Removing from Saved offers Undo and keeps the original save date.
- Removing a downloaded episode from Saved deletes its download once the Undo message has gone. The playing episode and local-folder files are kept.
- Saving or downloading from What's New also takes the episode out of What's New.
- Episode rows show a Saved mark and an offline mark.
- The Play button streams when the episode is not downloaded; the separate Stream button is gone.
- Bottom navigation: Home, Queue, Subscriptions, More. Inbox and Downloads are under More.
- No new-episode count badges in the bottom navigation, the drawer, or on podcasts (the podcast counter can be switched back on).
- Fix: version codes now continue upstream's numbering, so upstream's settings migrations no longer re-run on every update.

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
