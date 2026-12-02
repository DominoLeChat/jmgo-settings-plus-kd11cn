# Releasing (manual steps — nothing here is automated)

A release is **source only**. Never attach an APK (it is a derivative of proprietary software and is signed with a personal key).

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
