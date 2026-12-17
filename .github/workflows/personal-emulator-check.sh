#!/bin/bash
# Installs official AntennaPod and the fork side by side on an emulator, launches both,
# then imports a database made by the official app into the fork and checks that its
# downloaded episodes became Saved.
set -euo pipefail

FORK_APK="$1"
OFFICIAL_APK="$2"
FORK_PKG="$3"
REPORT="$4"
OFFICIAL_PKG="de.danoeh.antennapod"
WORK="$(mktemp -d)"
DB="Antennapod.db"

log() {
    echo "$*" | tee -a "$REPORT"
}

fail() {
    log "FAILED: $*"
    echo "::error title=Emulator check::$*"
    adb logcat -d > "$(dirname "$REPORT")/emulator-logcat.txt" 2>/dev/null || true
    exit 1
}

shell() {
    adb shell "$@" | tr -d '\r'
}

running() {
    [ -n "$(shell pidof "$1" || true)" ]
}

launch() {
    shell monkey -p "$1" -c android.intent.category.LAUNCHER 1 > /dev/null
}

sqlite() {
    sqlite3 "$1" "$2"
}

: > "$REPORT"
adb wait-for-device
adb logcat -c || true
log "Emulator: Android $(shell getprop ro.build.version.release) (API $(shell getprop ro.build.version.sdk))"

log "Installing official AntennaPod: $(basename "$OFFICIAL_APK")"
adb install -r "$OFFICIAL_APK" > /dev/null || fail "official app did not install"
log "Installing the fork: $(basename "$FORK_APK")"
adb install -r "$FORK_APK" > /dev/null || fail "fork did not install next to the official app"

PACKAGES="$(shell pm list packages)"
echo "$PACKAGES" | grep -qx "package:$OFFICIAL_PKG" || fail "official package missing after install"
echo "$PACKAGES" | grep -qx "package:$FORK_PKG" || fail "fork package missing after install"
log "Both packages installed: $OFFICIAL_PKG, $FORK_PKG"

launch "$OFFICIAL_PKG"
sleep 15
launch "$FORK_PKG"
sleep 15
running "$OFFICIAL_PKG" || fail "official app is not running after launch"
running "$FORK_PKG" || fail "fork is not running after launch"
log "Both apps launched and kept running"

shell am force-stop "$OFFICIAL_PKG"
shell am force-stop "$FORK_PKG"

adb root > /dev/null
sleep 3
adb wait-for-device
[ "$(shell whoami)" = "root" ] || fail "adb root is not available on this emulator image"

adb pull "/data/data/$OFFICIAL_PKG/databases" "$WORK/official" > /dev/null || fail "could not read the official app's database"
OFFICIAL_DB="$WORK/official/$DB"
[ -f "$OFFICIAL_DB" ] || fail "official app did not create $DB"
sqlite "$OFFICIAL_DB" "PRAGMA wal_checkpoint(TRUNCATE); PRAGMA journal_mode=DELETE;" > /dev/null
log "Official database version: $(sqlite "$OFFICIAL_DB" "PRAGMA user_version;")"
if [ -n "$(sqlite "$OFFICIAL_DB" "SELECT name FROM sqlite_master WHERE name='Saved';")" ]; then
    fail "official database unexpectedly has a Saved table"
fi

sqlite "$OFFICIAL_DB" "
INSERT INTO Feeds (id, title, download_url, keep_updated, state)
    VALUES (9001, 'Fixture podcast', 'https://example.invalid/fixture.xml', 0, 0);
INSERT INTO FeedItems (id, title, pubDate, read, feed, item_identifier, media, has_simple_chapters, auto_download)
    VALUES (9101, 'Downloaded, file missing', 1690000000000, 0, 9001, 'fixture-1', 9201, 0, 0),
           (9102, 'Downloaded long ago', 1680000000000, 1, 9001, 'fixture-2', 9202, 0, 0),
           (9103, 'Never downloaded', 1670000000000, 0, 9001, 'fixture-3', 9203, 0, 0);
INSERT INTO FeedMedia (id, feeditem, download_url, downloaded, file_url, filesize, mime_type, duration, position)
    VALUES (9201, 9101, 'https://example.invalid/1.mp3', 1700000000000,
            '/storage/emulated/0/Android/data/$OFFICIAL_PKG/files/media/Fixture/1.mp3', 1000, 'audio/mpeg', 600000, 0),
           (9202, 9102, 'https://example.invalid/2.mp3', 1,
            '/storage/emulated/0/Android/data/$OFFICIAL_PKG/files/media/Fixture/2.mp3', 1000, 'audio/mpeg', 600000, 0),
           (9203, 9103, 'https://example.invalid/3.mp3', 0, NULL, 1000, 'audio/mpeg', 600000, 0);
"
log "Added fixture: 1 podcast, 3 episodes, 2 of them downloaded with missing files"

FORK_DIR="/data/data/$FORK_PKG/databases"
FORK_UID="$(shell stat -c %u "/data/data/$FORK_PKG")"
shell rm -f "$FORK_DIR/$DB" "$FORK_DIR/$DB-wal" "$FORK_DIR/$DB-shm" "$FORK_DIR/$DB-journal"
shell mkdir -p "$FORK_DIR"
adb push "$OFFICIAL_DB" "$FORK_DIR/$DB" > /dev/null
shell chown "$FORK_UID:$FORK_UID" "$FORK_DIR" "$FORK_DIR/$DB"
shell chmod 660 "$FORK_DIR/$DB"
shell restorecon -R "$FORK_DIR" || true
log "Placed the official database in the fork, as the database import does"

launch "$FORK_PKG"
sleep 20
running "$FORK_PKG" || fail "fork crashed after opening the imported database"
shell am force-stop "$FORK_PKG"

adb pull "$FORK_DIR" "$WORK/fork" > /dev/null
FORK_DB="$WORK/fork/$DB"
SAVED="$(sqlite "$FORK_DB" "SELECT group_concat(feeditem) FROM (SELECT feeditem FROM Saved WHERE feeditem >= 9101 ORDER BY feeditem);")"
SNAPSHOT="$(sqlite "$FORK_DB" "SELECT group_concat(feeditem) FROM (SELECT feeditem FROM SavedImportSnapshot ORDER BY feeditem);")"
SAVED_AT_LEGACY="$(sqlite "$FORK_DB" "SELECT saved_at FROM Saved WHERE feeditem = 9102;")"
DOWNLOAD_FLAGS="$(sqlite "$FORK_DB" "SELECT group_concat(downloaded) FROM (SELECT downloaded FROM FeedMedia WHERE id >= 9201 ORDER BY id);")"
log "Saved after import: $SAVED"
log "Import snapshot: $SNAPSHOT"
log "Download flags after first launch: $DOWNLOAD_FLAGS"
[ "$SAVED" = "9101,9102" ] || fail "expected episodes 9101 and 9102 in Saved, found '$SAVED'"
[ "$SNAPSHOT" = "9101,9102" ] || fail "expected episodes 9101 and 9102 in the import snapshot, found '$SNAPSHOT'"
[ "$SAVED_AT_LEGACY" = "1680000000000" ] || fail "legacy download should use the publication date, found '$SAVED_AT_LEGACY'"

launch "$FORK_PKG"
sleep 10
running "$FORK_PKG" || fail "fork crashed on second launch"
shell am force-stop "$FORK_PKG"
adb pull "$FORK_DIR" "$WORK/fork2" > /dev/null
COUNT="$(sqlite "$WORK/fork2/$DB" "SELECT COUNT(*) FROM Saved WHERE feeditem >= 9101;")"
[ "$COUNT" = "2" ] || fail "second launch changed Saved: $COUNT rows"
log "Second launch left Saved unchanged"
log "Result: passed"
