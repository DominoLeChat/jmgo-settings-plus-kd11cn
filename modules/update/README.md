# Update & backup module

Self-contained Java module (package `com.jmgo.setting.update`, Java 8, API 21+, no library) used by the Settings+ app.

* **Update check.** Every user builds and signs Settings+ on their own computer with `settingsplus.sh`, so a release carries no APK. The app only checks whether a newer release exists, and tells the user to run `./settingsplus.sh <projector IP> --update`. The optional daily check is **off by default** and never installs anything.
* **Settings backup / restore.** Every `SharedPreferences` file of the app is saved as a readable `.properties` file: on demand in the app, or from the computer through adb (`settingsplus.sh --backup`, and automatically before every update). Passwords, tokens and keys are **never** written.

## Files

| File | Android API? | Role |
|---|---|---|
| `UpdateConfig` | no | repository (`REPO`, empty = online check disabled), limits, interval |
| `UpdateInfo` | no | parses and validates `update.properties` |
| `Versions`, `Hashing` | no | versionCode / firmware comparison, SHA-256 |
| `HttpFetch` | no | HTTPS-only GET with a size limit |
| `BackupCodec` | no | backup file format; secret filter |
| `PrefsBackup` | yes | reads and writes all prefs files, keeps 5 backups, external copy for adb |
| `UpdateManager` | yes | the check, one background thread, callbacks on the main thread |
| `UpdateCommandReceiver` | yes | adb-only backup/restore (protected by `android.permission.DUMP`) |
| `UpdateActivity` | yes | "Updates & backup" screen, remote-control friendly |

## Wiring

`app/build.sh` compiles `modules/update/src/java` when the folder exists and inserts
`manifest-permissions.xml` and `manifest-components.xml` at the `UPDATE_MODULE_PERMISSIONS` / `UPDATE_MODULE_COMPONENTS`
placeholders of the app manifest (`--no-update-module` turns it off). The only permission is `INTERNET`.
The app's *System ▸ Updates & backup* row starts `com.jmgo.setting.update.UpdateActivity`.
Set `UpdateConfig.REPO = "owner/name"` once the repository is public; while it is empty the screen says the online check is not configured and nothing touches the network.

## Release manifest (`update.properties`)

Attach it to each GitHub release (the app reads `https://github.com/<REPO>/releases/latest/download/update.properties`, a stable GitHub redirect: no API key, no rate limit):

```properties
format=1
package=org.settingsplus.kd11cn
versionCode=4001
versionName=1.0.1
minFirmware=1.1.52.6
model=KD11CN
notes=https://github.com/<REPO>/releases/tag/v1.0.1
```

Every field is validated with a strict pattern; one bad field rejects the manifest. The check reports "available" only for a strictly higher versionCode, a listed model and a firmware at least `minFirmware`.

## Backup format

```properties
#backup.format=1
meta.package=org.settingsplus.kd11cn
meta.versionCode=4000
meta.created=2026-12-03T08:00:00Z
p.<prefs file>/<key>=<type>:<value>      # b boolean · i int · l long · f float (raw bits) · s string · S string set
```

Restoring **merges** (keys absent from the backup are left alone), refuses another package, first makes a `pre-restore` backup, and the app must be restarted afterwards. Keys matching `password|passwd|pw_enc|secret|token|credential|private_key|api_key`, WebView and keystore files, and the updater's own state are skipped in both directions. The adb restore only reads a fixed file name in the app's own external folder; no path comes from the caller.

## Tests

* `modules/update/test/run_update_test.sh`: 28 JVM checks (manifest validation and hostile input, versions, backup round trip for every type, secret filter, HTTPS-only fetch with a size limit against a local server). `ANDROID_JAR=<android.jar>` also type-checks the Android classes.
* `test/test_settingsplus.sh`: the install/update script with a fake adb, build and signer (17 checks).

**To test on the projector:** the `am broadcast` result text on its Android version, D-pad focus on `UpdateActivity`, and a real backup → reinstall → restore cycle.
