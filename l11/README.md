# L11 build (the patched original settings app)

`build.sh` turns the original settings app of the projector (stock 8.1.1158, firmware 1.1.52.6) into Settings+ L11:

1. decode the stock app (apktool, JDK 17) → 2. apply the delta of `l11-inputs` (delete list, `modify.patch`, added files) → **checkpoint 1** (tree hash)
→ 3. our patches (`apply.sh`, `patches/`, `smali-added/`, `src/java`, `scripts/step_english.py`) plus the overlay → **checkpoint 2** (tree hash) and **3** (every APK entry equals the tested L11)
→ 4. layer 4: `modules/update` (in-app updater and backup, own code) with its manifest entries and an "Updates & backup" launcher icon → 5. sign.

`l11-inputs` is the pre-release of that name: `l11-inputs.tar.xz` (made with `make-inputs.sh`), its `.sha256`, and the original settings app. `VERSION` holds the L11 line's version name and code; changing it on `main` triggers `.github/workflows/release-l11.yml`, which rebuilds, checks, signs and publishes the APK and the `l11-*.properties` channel files.
`permissions.txt` lists the `adb shell` commands run after install. `install-l11.sh` is the simple installer attached to each release.

Any hash deviation stops the build: a difference is a pipeline bug. Functional changes are made as new patches on top (layer 3/4) with a higher version code, never by editing the delta.
