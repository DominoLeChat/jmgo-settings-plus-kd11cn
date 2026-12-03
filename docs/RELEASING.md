# Releasing

There are two kinds of release. Do not mix them.

## A. Source release of the patch-based build (L-series)

A release is **source only**. Never attach an APK: the patch-based build is a derivative of proprietary software and is signed with a personal key.

1. Run the audit greps from `CLAUDE.md` and the maintainer's manual list; make sure `git ls-files` shows no APK/key/log.
2. Update `CHANGELOG.md` and bump `VC`/`VN` defaults in `apply.sh` (versionCode strictly higher).
3. `git tag -s vX.Y -m "vX.Y"` (or `git tag -a`), then `git push origin main --tags`.
4. Build the source archive and hash it:
   ```
   git archive --format=tar.gz --prefix=jmgo-settings-plus-kd11cn-vX.Y/ -o /tmp/jmgo-settings-plus-kd11cn-vX.Y.tar.gz vX.Y
   sha256sum /tmp/jmgo-settings-plus-kd11cn-vX.Y.tar.gz
   ```
5. Fill `RELEASE_TEMPLATE.md` (notes + SHA-256) into a file, e.g. `/tmp/notes.md`, then:
   ```
   gh release create vX.Y /tmp/jmgo-settings-plus-kd11cn-vX.Y.tar.gz \
       --title "vX.Y — <title>" --notes-file /tmp/notes.md --draft
   ```
   Review the draft on GitHub, then publish it (`gh release edit vX.Y --draft=false`). Do **not** pass any `.apk`.
6. Verify the download hash matches the notes.

## B. Release of the Settings+ app (APK, stable or alpha)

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
