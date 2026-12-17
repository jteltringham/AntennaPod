# AntennaPod Personal: architecture notes

This file records how the fork changes upstream AntennaPod 3.13.0 and what was checked in the upstream code. Classes are named by their simple name; all live under `de.danoeh.antennapod`.

## Saved state

Saved is stored in its own table, following the pattern upstream uses for Favorites:

| Table | Columns | Purpose |
| --- | --- | --- |
| `Saved` | `id`, `feeditem` (unique), `feed`, `saved_at`, `origin` | One row per saved episode |
| `SavedImportSnapshot` | `feeditem` (primary key), `feed`, `file_url`, `downloaded`, `filesize`, `snapshot_at` | Downloaded state of an imported upstream database, captured before anything can change it |

`origin` is 0 for a user action (including a user-started download), 1 for a download converted from an upstream database, and 2 for the per-podcast "Add to Saved" new-episode action.

Episode queries add an `is_saved` column (`PodDBAdapter.SELECT_KEY_IS_SAVED`), which `FeedItemCursor` maps to the tag `FeedItem.TAG_SAVED`. `FeedItemFilter.IS_SAVED` and `NOT_SAVED` filter episode lists. `DBWriter.addSavedItems`, `removeSavedItems` and `toggleSavedItem` change the state; saving twice keeps the first `saved_at`.

Because Saved lives in its own table, no generic episode, media or feed write touches it. The only writes are `addSavedItems`, `removeSavedItems`, and the deletion of the episode itself (`PodDBAdapter.removeFeedItems`, used when a podcast is removed). Feed refreshes, stale in-memory episode objects written back with `setFeedItem`, `setItemList` or `setCompleteFeed`, played-state changes, and audio deletion all leave it unchanged; `SavedEpisodesTest` covers each of these.

Two upstream deletion paths now keep Saved episodes:

- `NonSubscribedFeedsCleaner` keeps a previewed, unsubscribed podcast that has a Saved episode (`Feed.hasEpisodeInApp`).
- A local-folder podcast no longer deletes a Saved episode whose file left the folder (`FeedDatabaseWriter`).

Unsubscribing still deletes the podcast's episodes, Saved ones included. The warning and the archive alternative are planned for Milestone 2.

## Converting an upstream database

`PodDBHelper.onOpen` calls `SavedImportConverter.convertIfNeeded` every time the database opens. If the `Saved` table is missing, the database came from upstream AntennaPod, and in one transaction the converter:

1. Creates `Saved` and `SavedImportSnapshot`.
2. Copies every downloaded episode (`FeedMedia.downloaded > 0`, local-folder podcasts excluded) into `SavedImportSnapshot`, with its original file path, download date and size.
3. Adds the same episodes to `Saved` with origin 1. `saved_at` is the download date, or the publication date when the download date is a legacy placeholder (values up to one day after 1970, such as the `1` very old versions stored).

Detection by table presence instead of a database version number is a deliberate deviation from the brief's "versioned migration". The fork keeps upstream's database version (3110000), so:

- A backup made by the fork can still be imported into official AntennaPod, which ignores the extra tables.
- A backup from a future upstream release is converted too, which a version-keyed step could skip.

The conversion is idempotent: once the table exists, it never runs again, and a user's later changes to Saved stay as they are.

### How upstream reconciles download flags (review item 7)

Checked in 3.13.0:

- `DatabaseExporter.importBackup` copies the backup file over the database after a version check. It does not touch download flags or file paths.
- Nothing clears download flags in bulk at import or start-up. `DatabaseMaintenanceWorker` only prunes the download log.
- Flags are cleared one episode at a time: `PlayActionButton` when the file is missing on Play, `DBWriter.deleteFeedMediaOfItem` (manual deletion, deletion after playback, automatic cleanup), and `DownloadServiceInterfaceImpl.cancel`.
- Automatic cleanup (`APCleanupAlgorithm`, `APQueueCleanupAlgorithm`) runs only through `makeRoomForEpisodes` during automatic downloads.

The conversion runs when the imported database is first opened, before any of these paths can run, so every originally downloaded episode becomes Saved, including those whose file is missing. The emulator check in CI confirms this on a device.

## Downloads

- `DownloadServiceInterface.downloadNow` is the path for downloads the user starts: the download button and, since this fork, multi-select Download (`EpisodeMultiSelectActionHandler`, upstream used the automatic path). It saves the episode, then enqueues the work with `WORK_DATA_USER_INITIATED`.
- `EpisodeDownloadWorker` saves the episode again on its first attempt before any network access, so the save is committed even if the process died after enqueueing. Retries do not re-save, so removing an episode from Saved while its download retries sticks.
- Automatic downloads (`download`) never save.
- The new-episode action `ADD_TO_SAVED` (code 4) saves new episodes of a podcast. As upstream locks the new-episode action to the inbox when automatic download is enabled, the two cannot be combined.

### Foreground execution

User-started downloads and manual refreshes call `setForegroundAsync` with a `dataSync` foreground service type, so Android treats them like playback. The `net/download/service` manifest declares `FOREGROUND_SERVICE_DATA_SYNC` and overrides WorkManager's `SystemForegroundService` with `foregroundServiceType="dataSync"`.

Android 12 and later refuse to start a foreground service from the background, except for listed cases such as battery-optimization exemption. When that happens, the transfer continues as ordinary background work.

### Diagnostics

Every failed download or feed refresh appends a diagnostics block to its download-log entry (`NetworkDiagnostics`):

- Execution mode and process state
- Whether the app's network access was blocked
- Default network, transport and validation
- Private DNS, Data Saver, Doze, Battery Saver, battery-optimization exemption and standby bucket

It contains no URLs, headers or credentials. The download log already shows these entries, so no new screen is needed to read them.

## Home: What's New and Saved

The Home destination (`HomeFragment.TAG`) now opens `WhatsNewFragment` or `SavedFragment`, whichever was used last (`HomeTabs`). Both are ordinary episode lists with a tab bar added under their toolbar; switching tabs replaces the fragment. There is no swipeable pager, because a horizontal swipe on an episode is a swipe action. Upstream's `HomeFragment` and its dashboard sections are unchanged and no longer used.

| Screen | Base class | Filter | Default sort |
| --- | --- | --- | --- |
| What's New | `InboxFragment` | New episodes published within the age limit (`FeedItemFilter.withPublishedAfter`) | Inbox sort order |
| Saved | `EpisodesListFragment` | `is_saved`, all podcast states, plus All, Unplayed, In progress or Offline | Date saved (`SortOrder.SAVED_NEW_OLD`) |

Other changes:

- `SortOrder.SAVED_OLD_NEW` and `SAVED_NEW_OLD` sort by `Saved.saved_at`. `FeedItemSortQuery` now also implements the podcast-title orders in SQL; before, they fell back to publication date.
- `DBWriter.removeNewFlagsPublishedBefore` backs "Mark older as reviewed". It only changes the new mark.
- `SaveActions` is the single place that saves (and clears the new mark) or removes with Undo. The episode menu, multi-select, `SaveSwipeAction` and the episode screen use it.
- `DBWriter.removeSavedItemsWithUndo` keeps the removed rows, so Undo restores the original save date and origin.
- Removing an episode from Saved also deletes its download (or cancels a running one), six seconds later so that Undo can stop it. The playing episode and local-folder files are kept. This follows the user's decision of 17 December 2026; the brief's first version said to keep the audio.
- `DownloadServiceInterfaceImpl.downloadNow` also clears the new mark, so a user-started download leaves What's New at once.
- `StreamActionButton` shows Play, and streaming is the default for episodes that are not downloaded (`prefStreamOverDownload` defaults to true), so the list button is Play whether or not the audio is on the phone.
- Bottom navigation shows the first three visible destinations plus More (upstream shows four). The default order is Home, Queue, Subscriptions, Downloads, Inbox, Episodes, and so on; it stays customisable.
- Count badges for new episodes are gone from the bottom navigation and the drawer. The podcast counter defaults to none and can be switched back on.

## Installing alongside official AntennaPod (review item 4)

| Item | Finding |
| --- | --- |
| Application ID | `io.github.jteltringham.antennapod` (`app/build.gradle`); debug adds `.debug` |
| Provider authority | `provider_authority` set per build type in `app/build.gradle`; it overrides the upstream default in `ui/i18n` |
| Other providers | Library providers (WorkManager, AndroidX startup) use `${applicationId}` |
| Internal intents | Every starter in `ui/app-start-intent` and `IntentUtils.sendLocalBroadcast` set the app's own package |
| Media button broadcasts | `MediaButtonStarter` sets the package |
| Notifications | Pending intents use `MainActivityStarter` or `ComponentName(context, class)`, both resolved in the app's own package |
| Widget, shortcuts, quick settings tile | Resolve components in the app's own package; no static shortcut XML names a package |
| Deep links | antennapod.org App Links and feed schemes stay declared. Android verifies the links only for the official app, so both apps offer to open them |
| Custom permissions | Only `${applicationId}`-prefixed permissions from AndroidX |

CI checks the result on every personal build:

- `personal-manifest-audit.py` reads the built APK's manifest. It fails when the package name differs from the expected ID, or when a provider authority or app-defined permission falls outside it.
- `personal-emulator-check.sh` installs the APK next to official AntennaPod 3.13.0 (F-Droid build) on an Android 14 emulator and launches both.

## Variants (review item 5)

Personal builds use the `free` variant.

| Function | free | play |
| --- | --- | --- |
| Playback, downloads, sync (gpodder.net, Nextcloud) | yes | yes |
| Android Auto | yes | yes |
| Chromecast | no (stub classes in `playback/cast/src/free`) | yes |
| Wear OS companion | no | yes (`WearListenerService`) |
| Up-to-date TLS on old Android versions | Conscrypt bundled | Google Play services security provider |

Android Auto only lists apps installed from a store. To use a sideloaded build in the car, enable developer settings in the Android Auto app and turn on "Unknown sources". This applies to both variants.
