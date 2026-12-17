# Building AntennaPod Personal

AntennaPod Personal is a personal fork of [AntennaPod](https://github.com/AntennaPod/AntennaPod), built by GitHub Actions as the `free` variant and installable alongside the official app.

## Upstream baseline

| Item | Value |
| --- | --- |
| Upstream release tag | 3.13.0 (newest stable release on 17 December 2026) |
| Upstream commit | 01a0ae43ea8d0e472660d6525df34902820c7520 |
| Fork created | 17 December 2026 |
| Gradle wrapper | 9.3.1 |
| Android Gradle Plugin | 9.0.1 |
| Java | Language level 21 (JDK 21 or newer) |
| Android SDK | compileSdk 36, targetSdk 36, minSdk 23 |
| Product flavours | `free`, `play` (dimension `market`); personal builds use `free` |
| Build types | `debug` (application ID suffix `.debug`), `release` (minified, signed) |
| Database version | 3110000 |

## Application identity

| Item | Release | Debug |
| --- | --- | --- |
| Application ID | `io.github.jteltringham.antennapod` | `io.github.jteltringham.antennapod.debug` |
| Provider authority | `io.github.jteltringham.antennapod.provider` | `io.github.jteltringham.antennapod.debug.provider` |
| Label | AntennaPod Personal | AntennaPod Personal Debug |

The application ID must never change: a different ID is a different app.

The Java package (`namespace`) stays `de.danoeh.antennapod` to keep the diff small. Internal intents and broadcasts already target the app's own package, so the two apps do not interfere. The antennapod.org App Links stay declared, but Android verifies them only for the official app, so such links show a chooser.

`versionName` keeps the upstream version first (`3.13.0-personal-0.1.0-alpha1`), because the User-Agent is `AntennaPod/<versionName>`.

`versionCode` is upstream's code for the base release (3130095 for 3.13.0) plus the CI run number, passed as the Gradle property `personalVersionCode` (0 for local builds). Upstream's `PreferenceUpgrader` runs a settings migration for every version code below the one it last saw. A code in upstream's range keeps those migrations from re-running on each personal update. The first personal builds used the bare run number, so `PreferenceUpgrader` treats any saved code below 1,000,000 as 3.13.0.

## Branches and upstream updates

- `develop`: upstream's default branch as it was when the fork was created. Not used for personal work.
- Commit `01a0ae43ea8d0e472660d6525df34902820c7520` (upstream tag 3.13.0): the unmodified upstream baseline, parent of both branches below.
- `baseline/3.13.0`: the baseline plus only the personal build workflow, to build unmodified upstream in CI.
- `personal/v0.1`: the development branch.

To bring in a later upstream release:

```
git remote add upstream https://github.com/AntennaPod/AntennaPod.git
git fetch upstream tag <new-release-tag>
git checkout personal/v0.1
git merge <new-release-tag>
```

Then update `UPSTREAM_TAG` and `UPSTREAM_COMMIT` in `.github/workflows/personal-build.yml` and the baseline table above.

## Continuous integration

`.github/workflows/personal-build.yml` runs on pushes to `personal/**` and `baseline/**`, on tags `personal-v*`, and on demand ("Run workflow" in the Actions tab).

On every run it:

1. Builds the `free` APK. Only `personal/**` branches and `personal-v*` tags use the personal signing key, and only when the key secrets exist. Everything else, `baseline/**` included, builds a debug test APK.
2. Checks the APK's application ID against the expected one: `io.github.jteltringham.antennapod` on personal refs, `de.danoeh.antennapod` on baseline refs, plus `.debug` for test APKs. It then audits the manifest's provider authorities and permissions (`personal-manifest-audit.py`).
3. Uploads the APK, checksum, build info and manifest audit as the artifact `...-UNVERIFIED`. Use it only to look at a build that failed later checks.
4. Runs the unit tests (`testFreeDebugUnitTest testDebugUnitTest`), then `checkstyle lint`.

On personal refs it also:

1. Installs the APK next to official AntennaPod 3.13.0 (the F-Droid build, as upstream attaches no APK to its GitHub releases) on an Android 14 emulator and launches both.
2. Copies a database made by the official app into the fork, as the database import does, and checks that its downloaded episodes became Saved (`personal-emulator-check.sh`).
3. After all checks pass, uploads the artifact `...-verified`, with `checks.txt` listing what passed.
4. Publishes the verified APK as a GitHub release:
    - Every push to `personal/v0.1` replaces the pre-release "Latest build" (tag `latest-build`). Install from there, for example through Releases in the GitHub app.
    - A `personal-v*` tag gets its own release.
    - A manual run with "Publish" ticked gets a numbered pre-release. The "Run workflow" button only appears once the workflow exists on the repository's default branch.

    Publishing needs the signing key, so baseline builds and test APKs are never published.

On failure, compile errors, test failures, lint, checkstyle and step errors appear as annotations on the run (`personal-annotate.py`).

Upstream's own workflows run only on `develop`, `master`, pull requests and issue events, so they stay idle on personal branches.

GitHub keeps Actions switched off on a new fork. Enable them once: open the Actions tab and confirm "I understand my workflows, go ahead and enable them".

## Variants

Personal builds use `free`. It has no Chromecast and no Wear OS companion; everything else, Android Auto included, works as in `play`. ARCHITECTURE.md lists the differences.

## Signing key (one-time setup)

Every APK must be signed with the same key, or Android refuses to install it as an update. Make the key once, on a computer with Java installed:

```
keytool -genkeypair -v -keystore antennapod-personal.jks -storetype PKCS12 -alias personal -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=AntennaPod Personal"
```

keytool asks for a password; use a long one. Then encode the file:

- macOS: `base64 -i antennapod-personal.jks | pbcopy`
- Linux: `base64 -w0 antennapod-personal.jks`
- Windows PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("antennapod-personal.jks")) | Set-Clipboard`

In the repository, open Settings > Secrets and variables > Actions > New repository secret, and add:

| Secret | Value |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | The encoded keystore |
| `SIGNING_PASSWORD` | The keystore password |

The key alias must be `personal`. Keep `antennapod-personal.jks` and its password backed up somewhere safe: without them, no further update can be installed over an existing installation. Never commit the keystore.

Until the secrets exist, CI builds a debug test APK (`...-test.apk`) signed with a throwaway key. It installs as a separate app (`.debug`) and cannot be updated in place.

## Installing

Download the APK from a release on the repository's Releases page, or from the artifact of a workflow run (a zip file). Allow installation from unknown sources when Android asks.

## Building locally

With JDK 21 and the Android SDK:

```
./gradlew :app:assembleFreeDebug
./gradlew :app:assembleFreeRelease -PreleaseStoreFile=/path/to/antennapod-personal.jks -PreleaseStorePassword=... -PreleaseKeyAlias=personal -PreleaseKeyPassword=...
```
