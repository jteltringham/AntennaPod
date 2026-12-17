# Test report

## Milestone 2, CI run of 17 December 2026

Commit `95c08d1` on `personal/v0.1` passed every check: signed release build, application ID and manifest audit, unit tests, checkstyle and lint, and the emulator check (side by side with official AntennaPod, database import conversion). The fork now opens on What's New, so the emulator check also confirms that the new Home screen starts without crashing.

New unit tests in `SavedEpisodesTest`:

- Undo after removing from Saved restores the original save date.
- Sorting by date saved, both directions.
- The What's New age limit, and Mark older as reviewed only clearing older new marks.

Not covered by CI: the Saved tab, the tab switch, swipe actions, the sort and filter dialogs, and Undo snackbars. These need a check on a phone.


## Milestone 1, CI run of 17 December 2026

Commit `9385ea1` on `personal/v0.1` passed every check in `personal-build.yml` (run time 12 minutes). The unmodified baseline (`baseline/3.13.0`) also built and passed its unit tests and lint, so no pre-existing upstream failures were found.

| Check | Result |
| --- | --- |
| Build of the free variant (debug test APK; no signing key configured yet) | passed |
| Application ID is `io.github.jteltringham.antennapod.debug` | passed |
| Manifest audit: provider authorities and app-defined permissions under the application ID | passed |
| Unit tests, all modules (`testFreeDebugUnitTest testDebugUnitTest`), including `SavedEpisodesTest` | passed |
| Checkstyle and lint | passed |
| Emulator (Android 14): installed next to official AntennaPod 3.13.0 (F-Droid build), both launched and kept running | passed |
| Emulator: database created by the official app, with a fixture of 3 episodes (2 downloaded, files missing), placed in the fork as the import does; on first launch both downloaded episodes became Saved and were recorded in the import snapshot, the legacy download date fell back to the publication date, and a second launch changed nothing | passed |

The detailed emulator log (`emulator-check.txt`) and manifest audit (`manifest-audit.txt`) are in the run's `-verified` artifact.

### Unit tests added

`SavedEpisodesTest` (Robolectric):

- Save and unsave; saving twice keeps the first save time.
- A feed refresh with changed episode data keeps Saved.
- Writing stale episode objects (`setFeedItem`, `setItemList`, `markItemsPlayed`, `setCompleteFeed`) keeps Saved.
- Deleting the audio file keeps Saved.
- `is_saved` and `not_saved` filters.
- Deleting a podcast removes its Saved rows.
- The new-episode action Add to Saved saves new episodes without marking them new or downloading them.
- An upstream database is converted on first open: downloaded episodes, including missing files and legacy download dates, become Saved; local-folder episodes and episodes never downloaded do not; later user changes survive reopening.
- A fork database is not converted again.

## Not yet verified

- A release build signed with the personal key (waiting for the signing secrets).
- The real database import through Settings > Import/Export, rather than the file placement the emulator check uses.
- On a real phone: foreground downloads, the fallback when Android refuses a foreground start, and the diagnostics text on a real network failure.
- Android Auto; it needs a car or the desktop head unit.
