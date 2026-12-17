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

`versionName` keeps the upstream version first (`3.13.0-personal-0.1.0-alpha1`), because the User-Agent is `AntennaPod/<versionName>`. `versionCode` is the CI run number, passed as the Gradle property `personalVersionCode` (1 for local builds).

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

`.github/workflows/personal-build.yml` runs on pushes to `personal/**` and `baseline/**`, on tags `personal-v*`, and on demand ("Run workflow" in the Actions tab). It:

1. Builds the `free` release APK signed with the personal key, or a `free` debug test APK when no key is configured.
2. Uploads the APK, its SHA-256 checksum and `build-info.txt` as a workflow artifact.
3. Runs the unit tests (`testFreeDebugUnitTest testDebugUnitTest`).
4. Runs `checkstyle lint`.
5. On failure, turns compile errors, test failures, lint and checkstyle errors into annotations (`personal-annotate.py`).
6. Publishes a GitHub release for a `personal-v*` tag, or a pre-release when started manually with "Publish" ticked. Publishing needs the signing key.

Upstream's own workflows run only on `develop`, `master`, pull requests and issue events, so they stay idle on personal branches.

GitHub keeps Actions switched off on a new fork. Enable them once: open the Actions tab and confirm "I understand my workflows, go ahead and enable them".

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
