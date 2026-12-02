# Build details

Pipeline of `apply.sh` (8 steps): check base SHA-256 → `apktool d` → delete the files listed in `patches/deleted-files.txt` → `scripts/step_english.py` (merge `values-en` into default resources, blank other locales, credits row) → copy `smali-added/` → `git apply --unidiff-zero` of every `patches/**/*.diff` (the base is pinned by SHA-256, so zero-context hunks apply at exact line numbers) → optional private overlay → versionCode/versionName → `javac`+`d8` of `src/java` → `apktool b` → add the MQTT dex as the next `classesN.dex` stored uncompressed → `zipalign -p 4` → sign v1/v2/v3 with your key.

Why zero-context diffs: they contain only the changed lines, not surrounding vendor code. They still contain the *removed* lines of the base (a few lines per hunk) — see `THIRD_PARTY.md`.

Reproducibility evidence (maintainer, 2026-12-02): base + public repo + private overlay gives a source tree identical file for file to the maintainer's L11 tree (17 461 files), and the built APK's entries equal the delivered L11 APK (only the signature differs). Without the overlay the iris/aperture classes are absent: that build was **not** run.

Deleted files (`patches/deleted-files.txt`) are names only (Russian keyboard, donation/support screens, OTA guard, GitHub updater, obfuscated classes replaced by ports).
