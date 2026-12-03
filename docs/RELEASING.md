# Releasing

There are two kinds of release. Do not mix them.

Two release lines, both built, signed and published by GitHub Actions with the same project key. Nobody handles an APK by hand.

* **Stand-alone app** (`app/VERSION`, `release.yml`, tags `vX.Y.Z[-alpha.N]`, channel files `stable|alpha.properties`).
* **L11 line** (`l11/VERSION`, `release-l11.yml`, tags `vX.Y.Z-l11-…`, channel files `l11-stable|l11-alpha.properties`): the patched original settings app, built from the pre-release `l11-inputs` (see `l11/README.md`); the release also carries `install-l11.sh`. A name containing `alpha` goes to the alpha channel only.

## Stand-alone app: details

Releases are built, signed and published by GitHub Actions (`.github/workflows/release.yml`) as soon as a change of `app/VERSION` reaches `main`. Pushing a tag `vX.Y.Z[-alpha.N]` also works. Nobody handles the APK by hand.

**One-time setup (maintainer):**
1. Create the project signing key **once**, keep it offline with a backup (losing it means every user has to reinstall):
   ```sh
   keytool -genkeypair -keystore settingsplus-release.p12 -storetype PKCS12 -alias settingsplus \
           -keyalg RSA -keysize 3072 -validity 36500 -dname "CN=SettingsPlus"
   ```
2. Store it as repository secrets (Settings ▸ Secrets and variables ▸ Actions), from the folder holding the key:
   ```sh
   base64 -w0 settingsplus-release.p12 | gh secret set SETTINGSPLUS_KEYSTORE_B64
   gh secret set SETTINGSPLUS_KS_PASS          # type the keystore password when asked
   ```
3. The repository must be **public** so that projectors can download releases without an account.

**Each release:**
1. Same audit as A.1.
2. Set `app/VERSION` to `<versionName> <versionCode>`, for example `1.0.2-alpha.1 4002` or `1.0.2 4003`. The versionCode must be strictly higher than the channel's current one; the workflow refuses otherwise.
3. Merge to `main`. The workflow creates the tag `v<versionName>` and the release by itself. If that release already exists, it does nothing.
   * A version with a `-` (`1.0.2-alpha.1`) creates a **pre-release** and updates the **alpha** channel only.
   * A plain version (`1.0.2`) creates a normal release and updates **both** channels.
4. The workflow builds the app with `UpdateConfig.REPO` set to this repository and signs it with the project key. It then publishes the release with the APK and rewrites `stable.properties` / `alpha.properties` in the `channels` pre-release. Do not delete that pre-release.
5. On the projector: *Check for updates* on the matching channel must offer the new version.

If a release build fails at the `aapt2 link` step, Ubuntu's aapt2 is too old for android-34: download a recent `com.android.tools.build:aapt2:<ver>:linux` from Google Maven in the workflow, pin its SHA-256, and pass `AAPT2=<path>` to `app/build.sh`. 

Rollback of a bad release: publish a fixed version with a **higher** versionCode. Android refuses downgrades in place.
