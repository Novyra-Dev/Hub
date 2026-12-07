# Hub

Your sites in one place. A card for every website: tap it and it opens in your default browser. Each card shows when you last opened it from Hub.

## Features
- **Share to Hub**: share a link from any app and it opens the Add dialog with the link and title filled in.
- **Pin and sort**: pin sites to the top, and sort by recent, most visited, A-Z or newest.
- **Export and import**: save all sites to a JSON file and add them back later. Duplicates are skipped.

## Privacy
No account, no analytics and no INTERNET permission. CI fails the build if one is added. "Last visited" counts only visits made through Hub. See [PRIVACY.md](PRIVACY.md).

## Download

[![Latest release](https://img.shields.io/github/v/release/Novyra-Dev/hub?label=latest%20APK&logo=android&color=3DDC84)](https://github.com/Novyra-Dev/hub/releases/latest)

- **If a release exists** (the badge above shows a version): download [`hub.apk`](https://github.com/Novyra-Dev/hub/releases/latest/download/hub.apk) from the [latest release](https://github.com/Novyra-Dev/hub/releases/latest) and open it.
- **If there is no release yet**: open the [Actions](https://github.com/Novyra-Dev/hub/actions/workflows/build.yml) tab, open the latest successful run, and download the `hub-apk` artifact (a zip that contains `hub.apk`). Unzip it and open the APK.

Android may ask you to allow installing from your browser or file manager.

**Updating:** every build is signed with the same key, so a new APK installs over the old one as an update. Your data stays. Do not uninstall first. (An APK built before the key was fixed was signed with a different key. Remove that one once, then future updates install normally.)

## Build

Push to GitHub. The workflow in `.github/workflows/build.yml` installs JDK 17 and Gradle 8.9, runs the checks and unit tests, builds a signed APK, uploads it as the `hub-apk` artifact and publishes it to the GitHub Release `v<versionName>`.

To build locally you need JDK 17, the Android SDK (platform 35) and Gradle 8.9 (there is no Gradle wrapper in the repo): `gradle :app:assembleRelease`. The APK is created in `app/build/outputs/apk/release/`.

**Signing:** the private key is not in the repository. Add these repository secrets (Settings > Secrets and variables > Actions): `KEYSTORE_B64` (the keystore as base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Use the same key in every build and never change it once people have installed the app. Without the secrets the build still works, but it is signed with a temporary debug key and no release is published.

## License
MIT. See [LICENSE](LICENSE).

From Novyra.
