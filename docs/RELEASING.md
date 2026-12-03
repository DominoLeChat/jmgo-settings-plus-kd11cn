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

## B. App release of the open-source app (with APK, picked up by the updater)

Only for a build that contains **no proprietary code** (the open-source app). The in-app updater and `update.sh` read the release marked **Latest**.

1. Same audit as A.1; versionCode strictly higher than the previous release; same package `com.jmgo.setting.clone`.
2. Build and sign with the **maintainer's release key** (never a new key: users would have to uninstall and lose their settings).
3. `scripts/make_update_manifest.sh out/<signed>.apk --notes https://github.com/<owner>/<repo>/releases/tag/vX.Y.Z`
   → writes `update.properties` and names the APK `JMGO-SettingsPlus-<versionName>.apk`.
4. Check the manifest against a test projector before publishing: `./update.sh <IP> --from out/ --check`.
5. `gh release create vX.Y.Z out/JMGO-SettingsPlus-X.Y.Z.apk out/update.properties --title "Settings+ X.Y.Z" --notes-file notes.md --draft`,
   review, then publish. Leave "Set as latest release" ticked; pre-releases are ignored by the updater.
6. From a projector running the previous release: *Check for updates* must offer the new version.

Rollback of a bad release: publish a new release with a **higher** versionCode (Android refuses downgrades in place); users can also reinstall the previous APK after uninstalling and restoring a backup.
