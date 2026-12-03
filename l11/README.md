# L11 generator

`build.sh` turns the original settings app of the projector (stock 8.1.1158, firmware 1.1.52.6) into Settings+ L11:

1. decode the stock app (apktool, JDK 17) → 2. apply the delta of `l11-inputs` (delete list, `modify.patch`, added files) → **checkpoint 1** (tree hash)
→ 3. our patches (`apply.sh`: `patches/`, `smali-added/`, `src/java`, `step_english.py`) plus the overlay → **checkpoint 2** (tree hash) and **3** (every APK entry equals the tested L11)
→ 4. `updater/` (in-app updater and settings backup) with its manifest entries and an "Updates & backup" launcher icon → 5. sign.

| Path | Role |
|---|---|
| `build.sh` | whole build with the checkpoints; `--stock APK --inputs DIR [--keystore …]` |
| `apply.sh` | layers 3 and 4: patches, own classes, Java → dex, apktool build, zipalign, signing |
| `patches/`, `smali-added/`, `src/java/`, `step_english.py` | our changes to the original app |
| `updater/` | in-app updater (stable/alpha channels), settings backup/restore, adb receiver |
| `permissions.txt` | `adb shell` commands run after install (`{pkg}` = `com.jmgo.setting.clone`) |
| `VERSION` | version name and code of the release line; changing it on `main` triggers the release workflow |
| `make-inputs.sh`, `hashtree.sh`, `compare_apk.py` | maintainer tools: pack the inputs, hash trees, compare APK entries |

`l11-inputs` is the pre-release of that name: `l11-inputs.tar.xz` (made with `make-inputs.sh`), its `.sha256`, and the original settings app.
Any hash deviation stops the build: a difference is a pipeline bug. Functional changes are made as new patches on top (layer 3/4) with a higher version code, never by editing the delta.
