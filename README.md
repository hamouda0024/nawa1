# NQ-Agent

An on-device Arabic/Darija assistant for Android: Arabic normalization, a hybrid intent router, an extractive summarizer, BM25 retrieval, an opt-in web fetcher with a kill-switch, and a Room-backed audit log. See `DECISIONS.md` for the architecture and `BENCHMARKS.md` for measurements.

- Application ID: `com.aistudio.nqagent.k7m4xp`
- Min SDK: 24 (Android 7.0) · Target SDK: 36
- Language: Kotlin · Build: Gradle (Kotlin DSL)

## Building locally

Requirements: JDK 17 and an Android SDK with platform 36 installed.

```bash
# point Gradle at your local SDK (this file is git-ignored)
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

# the debug signing config expects a keystore at the repo root (git-ignored)
keytool -genkeypair -v -keystore debug.keystore \
  -storepass android -alias androiddebugkey -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"

./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Never commit `local.properties`, `debug.keystore`, `*.jks`, `*.keystore` or `.env` files; they are all listed in `.gitignore`.

## Downloading the APK from GitHub Actions

The workflow `.github/workflows/android-build.yml` runs on every push to a `feature/*` branch, on every pull request, on every `v*` tag, and manually. It installs JDK 17 and the Android SDK, runs the unit tests, builds the debug APK, uploads it as a build artifact named `nq-agent-debug-apk`, and — for tag builds — attaches it to a GitHub Release.

1. Open the **Actions** tab of the repository: <https://github.com/hamouda0024/nawa1/actions>.
2. Pick the workflow run for your branch or pull request (the newest green ✓ run is the one you want).
3. In the run summary, scroll to the **Artifacts** section at the bottom.
4. Click **nq-agent-debug-apk** to download `nq-agent-debug-apk.zip` (artifacts require being signed in to GitHub).
5. Unzip it — inside is `app-debug.apk`. That is the installable file.

Artifacts expire after 90 days (GitHub's default) and are only kept for successful runs; if a run failed, the artifact will not exist.

### Running the build manually

Use this when you have not pushed anything and still want a fresh APK. It requires the workflow to exist on the default branch (`main`); GitHub only reads the manual-run definition from there.

1. Open <https://github.com/hamouda0024/nawa1/actions> and pick **Android Build** in the left sidebar.
2. Click **Run workflow** (top right), choose the branch or tag to build from in the dropdown, and confirm with **Run workflow**.
3. Wait for the green ✓ on the new run, then download `nq-agent-debug-apk` from its **Artifacts** section, exactly as above.

Without the button (for example before the workflow reaches `main`), you can re-run any previous build with **Re-run all jobs** on its run page.

## Releasing an APK as a GitHub Release

Pushing a tag that starts with `v` builds the APK and attaches `app-debug.apk` to a GitHub Release for that tag, so it can be downloaded from the repository's **Releases** page instead of the Actions tab:

```bash
# from the branch or commit you want to release
git tag v1.0.0
git push origin v1.0.0
```

The workflow then creates (or updates) the release for `v1.0.0`, generates the release notes, and uploads the APK — no manual upload needed. The release page is at <https://github.com/hamouda0024/nawa1/releases>. Downloading release assets without signing in requires the repository to be **public**; on a private repository, visitors must sign in to GitHub. Tag builds still require the usual debug keystore generated inside CI, so no signing secrets are stored in the repository.

## Installing the APK on an Android phone

The APK is signed with the standard Android debug key, so it installs outside the Play Store, but you must allow installation from the app you use to open it.

**Option A — copy the file to the phone**

1. Transfer `app-debug.apk` to the phone (USB cable, Google Drive, or email it to yourself).
2. Open it with the phone's **Files** app.
3. When Android warns that installation from this source is blocked, tap **Settings** in the dialog and enable **Allow from this source** (on some versions: *Install unknown apps* → the file manager → allow).
4. Tap **Install**, then **Open**. The app appears in the launcher as **NQ-Agent**.

**Option B — install over USB with adb**

```bash
adb devices            # confirm the phone is listed as "device"
adb install -r app-debug.apk
```

On the phone, enable **Developer options → USB debugging** first.

**Notes**

- To update an already installed build with a new one, install it over the old version (`-r` with adb) instead of uninstalling; the debug key is the same for every CI run, so in-place updates work.
- `INSTALL_FAILED_UPDATE_INCOMPATIBLE` means the installed app was signed with a different key: uninstall the old copy, then install again.
- `INSTALL_FAILED_VERSION_DOWNGRADE` means you are installing an older build over a newer one: uninstall first.
- This debug APK is for testing only. A Play Store release needs a private release keystore and an `assembleRelease` build; do not commit that keystore.
