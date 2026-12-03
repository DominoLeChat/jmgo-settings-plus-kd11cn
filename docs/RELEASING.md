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

## B. Release of the Settings+ app (no APK)

Users build and sign the app on their own computer (`settingsplus.sh`), so a release is a git tag plus a small manifest. Never attach an APK.

1. Same audit as A.1. Bump `app/VERSION` (`<versionName> <versionCode>`, versionCode strictly higher).
2. Check on a test projector: `./settingsplus.sh <IP> --check`, then a real install over the previous release (`./settingsplus.sh <IP>`). Settings must survive, and a backup must appear in `backups/`.
3. Tag: `git tag -a vX.Y.Z -m "Settings+ X.Y.Z" && git push origin vX.Y.Z`. `settingsplus.sh --update` checks out the highest `v*` tag.
4. Write `update.properties` (format in `modules/update/README.md`) with the same versionCode/versionName.
5. `gh release create vX.Y.Z update.properties --title "Settings+ X.Y.Z" --notes-file notes.md --draft`, review, publish, and keep "Set as latest release" ticked: the in-app check reads the latest release.
