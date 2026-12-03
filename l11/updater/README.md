# Update & backup module

Self-contained Java module (package `com.jmgo.setting.update`, Java 8, API 21+, no library) used by the Settings+ app.

* **In-app updates from GitHub Releases, two channels.** *Stable* (default) or *Alpha*. The user goes from *Check for updates* to *Download and back up*, then to *Install update*. Android shows its own confirmation, and nothing installs silently. The optional daily check is **off by default** and only reports that an update exists.
* **Settings backup / restore.** Every `SharedPreferences` file of the app is saved as a readable `.properties` file. This happens automatically before each update, on demand in the app, or from a computer through adb (`settingsplus.sh --backup`). Passwords, tokens and keys are **never** written.

Official releases are built and signed by the release workflow (`.github/workflows/release.yml`) with the project key. A personal build (`settingsplus.sh --build`) has another key, and Android refuses to update it from a release. The app detects this and explains it instead of failing.

## Files

| File | Android API? | Role |
|---|---|---|
| `UpdateConfig` | no | repository (`REPO`, empty in the source, filled in by the release workflow), channels, limits |
| `UpdateInfo` | no | parses and validates a channel file |
| `Versions`, `Hashing` | no | versionCode / firmware comparison, SHA-256 |
| `HttpFetch` | no | HTTPS-only GET and download with a size limit, `.part` file, progress |
| `BackupCodec` | no | backup file format; secret filter |
| `PrefsBackup` | yes | reads and writes all prefs files, keeps 5 backups, external copy for adb |
| `ApkInstaller` | yes | checks size, SHA-256, package, versionCode and signer; PackageInstaller session |
| `InstallStatusReceiver` | yes | shows Android's confirmation and reports the result |
| `UpdateManager` | yes | channel, check / download / install, one background thread |
| `UpdateCommandReceiver` | yes | adb-only backup/restore (protected by `android.permission.DUMP`) |
| `UpdateActivity` | yes | "Updates & backup" screen: channel choice, buttons, remote-control friendly |

## Wiring

`app/build.sh` compiles `modules/update/src/java` when the folder exists and inserts `manifest-permissions.xml`
(`INTERNET`, `REQUEST_INSTALL_PACKAGES`) and `manifest-components.xml` at the app manifest's placeholders.
`REQUEST_INSTALL_PACKAGES` only lets the app *open* Android's installer. Android also asks the user once to allow "Install unknown apps" for Settings+.

## Channel files

The fixed pre-release `channels` holds `stable.properties` and `alpha.properties`. The app reads
`https://github.com/<REPO>/releases/download/channels/<channel>.properties`. The release workflow writes the files with `scripts/make_channel_file.sh`:

```properties
format=1
channel=alpha
package=org.settingsplus.kd11cn
versionCode=4002
versionName=1.0.2-alpha.1
tag=v1.0.2-alpha.1
apk=SettingsPlus-1.0.2-alpha.1.apk
size=12345678
sha256=<SHA-256 of the APK>
signerSha256=<SHA-256 of the signing certificate>
minFirmware=1.1.52.6
model=KD11CN
notes=https://github.com/<REPO>/releases/tag/v1.0.2-alpha.1
```

The APK URL is always built as `https://github.com/<REPO>/releases/download/<tag>/<apk>`, so a channel file cannot point anywhere else. Before installing, the app checks:

* every field against a strict pattern;
* a versionCode strictly higher than the installed one;
* the model and firmware;
* the exact size and the SHA-256;
* the package name and versionCode inside the APK;
* the signer, which must equal the installed app's.

A stable release also updates the alpha channel, so alpha users never stay behind stable.

## Backup format

```properties
#backup.format=1
meta.package=org.settingsplus.kd11cn
meta.versionCode=4000
meta.created=2026-12-03T08:00:00Z
p.<prefs file>/<key>=<type>:<value>      # b boolean · i int · l long · f float (raw bits) · s string · S string set
```

Restoring **merges**: keys absent from the backup are left alone. It refuses another package, first makes a `pre-restore` backup, and the app must be restarted afterwards. Some data is skipped in both directions: keys matching `password|passwd|pw_enc|secret|token|credential|private_key|api_key`, WebView and keystore files, and the updater's own state, which includes the chosen channel.

## Tests

* `modules/update/test/run_update_test.sh`: 33 JVM checks covering channel file validation and hostile input (path in the tag or the APK name, unknown channel…), versions, a backup round trip for every type, the secret filter, and HTTPS-only download with size and hash checks against a local server. `ANDROID_JAR=<android.jar>` also type-checks the Android classes.
* `test/test_settingsplus.sh`: the installer, with a fake adb, build and signer, and channel files made by the real `make_channel_file.sh`.

**Still to test on the projector:** a PackageInstaller self-update on its Android build, the "Install unknown apps" prompt, the `am broadcast` output, and D-pad focus on `UpdateActivity`.
