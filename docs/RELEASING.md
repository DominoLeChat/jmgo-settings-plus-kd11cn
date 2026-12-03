# Releasing

Releases are built, checked, signed with the project key and published by GitHub Actions (`.github/workflows/release.yml`). Nobody handles an APK by hand.

**One-time setup (maintainer):**
1. Create the project signing key **once**, keep it offline with a backup (losing it means every user has to reinstall):
   ```sh
   keytool -genkeypair -keystore settingsplus-release.p12 -storetype PKCS12 -alias settingsplus \
           -keyalg RSA -keysize 3072 -validity 36500 -dname "CN=SettingsPlus"
   ```
2. Store it as repository secrets: `base64 -w0 settingsplus-release.p12 | gh secret set SETTINGSPLUS_KEYSTORE_B64` and `gh secret set SETTINGSPLUS_KS_PASS`.
3. The repository must be **public** so that projectors can download releases without an account.
4. The pre-release `l11-inputs` holds the build inputs (`l11/make-inputs.sh` builds `l11-inputs.tar.xz` from the maintainer's workbench; the original settings app is attached too). The pre-release `channels` is created by the workflow: do not delete either.

**Each release:**
1. Set `l11/VERSION` to `<versionName> <versionCode>`, e.g. `1.0.0-l11-alpha.3 3872`. The versionCode must be strictly higher than the channel's current one.
2. Merge to `main`. The workflow builds with `l11/build.sh` (all 3 checkpoints must pass), signs, creates the tag `v<versionName>` and the release (APK + `install-l11.sh`), and rewrites the channel files `l11-alpha.properties` (and `l11-stable.properties` for a name without `alpha`) on the `channels` pre-release.
3. On the projector: *Check for updates* on the matching channel must offer the new version.

Rollback of a bad release: publish a fixed version with a **higher** versionCode (Android refuses downgrades in place).
