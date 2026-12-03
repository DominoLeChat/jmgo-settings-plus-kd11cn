# Update & backup module

Self-contained Java module (package `com.jmgo.setting.update`, Java 8, no library) that gives the app:

* **Semi-automatic updates from GitHub Releases** — *Check for updates* → *Download and back up* → *Install update*. Android always shows its own confirmation screen; nothing installs silently. An optional daily check (OFF by default) only tells you an update exists.
* **Settings backup / restore** — every `SharedPreferences` file of the app, written as a readable `.properties` file. Made automatically before each update, on demand, or from a computer through adb (`update.sh`). Passwords, tokens and keys are **never** written.

It is **not wired into the current patch-based build** (`apply.sh` / `tools/build_java.sh` do not compile `modules/`), so it changes nothing in L11 or earlier builds. It is meant for the open-source app.

## Files

| File | Android API? | Role |
|---|---|---|
| `UpdateConfig` | no | repository (`REPO`, empty = updater disabled), limits, intervals |
| `UpdateInfo` | no | parses and validates `update.properties` (release manifest) |
| `Versions`, `Hashing` | no | versionCode / firmware comparison, SHA-256 |
| `HttpFetch` | no | HTTPS-only GET with size limit, `.part` file, progress |
| `BackupCodec` | no | backup file format; secret filter |
| `PrefsBackup` | yes | reads/writes all prefs files, keeps 5 backups, external copy for adb |
| `ApkInstaller` | yes | checks size, SHA-256, package, versionCode, signer; PackageInstaller session |
| `InstallStatusReceiver` | yes | shows Android's confirmation; reports the result |
| `UpdateManager` | yes | the flow, one background thread, callbacks on the main thread |
| `UpdateCommandReceiver` | yes | adb-only backup/restore (protected by `android.permission.DUMP`) |
| `UpdateActivity` | yes | "Updates & backup" screen, remote-control friendly |

## Wiring it into the app

1. Compile `modules/update/src/java` with the app (it only needs `android.jar`, API 21+).
2. Manifest (inside `<manifest>` / `<application>`):
   ```xml
   <uses-permission android:name="android.permission.INTERNET"/>
   <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES"/>

   <activity android:name="com.jmgo.setting.update.UpdateActivity" android:exported="false"
             android:label="Updates &amp; backup"/>
   <receiver android:name="com.jmgo.setting.update.InstallStatusReceiver" android:exported="false"/>
   <receiver android:name="com.jmgo.setting.update.UpdateCommandReceiver" android:exported="true"
             android:permission="android.permission.DUMP"/>
   ```
   `REQUEST_INSTALL_PACKAGES` is the one new permission: it only lets the app *open* Android's installer, and Android additionally asks the user once to allow "Install unknown apps" for Settings+.
3. Add a menu row (e.g. *System ▸ Updates & backup*) that starts `UpdateActivity`.
4. Optional: call `UpdateManager.get(ctx).maybeAutoCheck(listener)` at app start (does nothing unless the user ticked the daily check).
5. Set `UpdateConfig.REPO = "owner/name"` of the **public** repository that publishes releases. While it is empty the screen says "Online updates are not configured" and nothing touches the network.

## Release manifest (`update.properties`)

Attach it to every GitHub release next to the APK; the app and `update.sh` read
`https://github.com/<REPO>/releases/latest/download/update.properties` (a stable GitHub redirect: no API key, no rate limit).
Generate it with `scripts/make_update_manifest.sh <signed.apk>`:

```properties
format=1
package=com.jmgo.setting.clone
versionCode=3863
versionName=1.0.0
apk=JMGO-SettingsPlus-1.0.0.apk
size=12345678
sha256=<SHA-256 of the APK>
signerSha256=<SHA-256 of the signing certificate>
minFirmware=1.1.52.6
model=KD11CN
notes=https://github.com/<REPO>/releases/tag/v1.0.0
```

Checks before installing: manifest fields validated (strict patterns, no paths or URLs in `apk`), versionCode strictly higher, model and firmware supported, exact size, SHA-256, package name and versionCode inside the APK, signer equal to the installed app's (otherwise the user is told that an uninstall would be needed and nothing happens).

## Backup format

```properties
#backup.format=1
meta.package=com.jmgo.setting.clone
meta.versionCode=3862
meta.created=2026-12-03T08:00:00Z
p.<prefs file>/<key>=<type>:<value>      # b boolean · i int · l long · f float (raw bits) · s string · S string set
```

Restoring **merges** (keys not in the backup are left alone), refuses other packages, makes a `pre-restore` backup first, and the app must be restarted afterwards. Keys matching `password|passwd|pw_enc|secret|token|credential|private_key|api_key`, WebView and keystore files and the updater's own state are skipped both ways.

## Tests

* `modules/update/test/run_update_test.sh` — 31 JVM checks (manifest validation and hostile inputs, versions, backup round-trip of every type, secret filter, HTTPS-only download with size/hash checks against a local server). `ANDROID_JAR=<android.jar>` also type-checks the Android classes.
* `test/test_update.sh` — `update.sh` and `scripts/make_update_manifest.sh` with a fake adb (15 checks).

**Not verified yet (needs a device):** PackageInstaller self-update on the projector's Android build, the "Install unknown apps" prompt on the JMGO launcher, `am broadcast` result text on that Android version, D-pad focus on `UpdateActivity`.
