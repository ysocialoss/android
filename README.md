# ysocial for Android

> *The native Android client for ysocial, written in Kotlin with Jetpack Compose.*

This is the Android app (`cc.ysocial.android`). It is built on the shared Kotlin Multiplatform core ([`shared`](https://git.ysocial.cc/shared)), which provides the API contracts, API calls and authentication, so the app itself holds only UI and platform code.

Full documentation lives at [docs.ysocial.cc](https://docs.ysocial.cc).


## Highlights

- Jetpack Compose UI for the home feed, posts, profiles, direct messages and settings
- Realtime updates over the same API the web client uses
- Builds `shared` from source next to this project, so changes to both are tested together
- Debug builds talk to the API on your computer; release builds talk to `https://ysocial.cc`
- Minimum Android 7.0 (API 24)


## Overview

| Folder | Contents |
| --- | --- |
| `app/src/main/java/cc/ysocial/android/auth` | Sign-in and onboarding |
| `app/src/main/java/cc/ysocial/android/home` | Home feed |
| `app/src/main/java/cc/ysocial/android/post` | Post cards, post screen and post actions |
| `app/src/main/java/cc/ysocial/android/profile` | Profiles |
| `app/src/main/java/cc/ysocial/android/dm` | Direct messages |
| `app/src/main/java/cc/ysocial/android/realtime` | Live updates |
| `app/src/main/java/cc/ysocial/android/settings` | Settings |
| `app/src/main/java/cc/ysocial/android/navigation`, `ui` | Navigation and shared UI |
| `icons` | Branding source files |

Errors from the API are shown with a trace code such as `YS-2004`. See the [error code reference](https://docs.ysocial.cc/reference/error-codes).


## Usage

Build and install a debug build on a connected device:

```sh
./gradlew :app:installDebug
```

Debug builds use `http://localhost:3100`. To reach the API running on your computer from a USB or wireless adb device, forward the port:

```sh
adb reverse tcp:3100 tcp:3100
adb reverse tcp:3000 tcp:3100   # APP_ORIGIN, used by the sign-in redirect
```

To use another API, set `ysocial.apiUrl=` in `local.properties`.


## Installation

Requirements:

- Android Studio or the Android SDK, with `ANDROID_HOME` set
- A JDK for Gradle (the one bundled with Android Studio works)
- The [`shared`](https://git.ysocial.cc/shared) repository cloned next to this one, as `../shared`

```sh
git clone https://git.ysocial.cc/shared
git clone https://git.ysocial.cc/android.git
cd android
./gradlew :app:assembleDebug
```

### Release builds

```sh
./gradlew :app:assembleRelease
```

Release builds are signed from `keystore.properties` in this folder (gitignored), with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Without that file the release build is unsigned.

### Test builds and forced updates

While testing, release builds check `latest.json` in [`ysocialoss/android-testing-releases`](https://github.com/ysocialoss/android-testing-releases) on every launch and resume. If it lists a newer `versionCode`, the app is blocked behind an "Update required" screen whose button downloads the new APK. If the check fails (offline, host down), the app opens normally. Debug builds never check.

- `versionCode` is the commit count of this repo (`-Pysocial.versionCode=N` overrides it), so commit before building a test release.
- To publish one, clone the releases repo next to this one and run `scripts/release-test.sh --publish "optional notes"`. It builds, copies `apks/ysocial-<code>.apk`, writes `latest.json`, and commits and pushes both to `main`. Without `--publish` it only stages them; `scripts/publish-test.sh` pushes what's staged.
- `ysocial.updateManifestUrl=` in `local.properties` points the check elsewhere; leave it empty to turn it off.
- **Changelog ("What's new")**: write the build's changes under `unreleased` in the releases repo's `changelog.json` before running the script. It moves them into a release for the new `versionCode`, and after updating, testers get a "What's new" popup with every build since the one they last confirmed, ending in a thanks for testing. The profile's megaphone button shows the whole list. Entries look like `{ "category": "new", "title": "…", "body": "one point per line" }`; categories are `new`, `improved`, `fixed`, `removed` and `technical`. Debug builds read the same file (`ysocial.changelogUrl=` in `local.properties` points them elsewhere).
- **Before the public release**, set the `updateManifestUrl` default in `app/build.gradle.kts` to `""`.


## Contributing

Open an issue or a pull request. Changes to API calls or models usually belong in `shared`, not here.


## Further reading

- [Repository layout](https://docs.ysocial.cc/introduction/repository-layout)
- [Authentication](https://docs.ysocial.cc/guides/authentication)
- [Realtime](https://docs.ysocial.cc/guides/realtime)
