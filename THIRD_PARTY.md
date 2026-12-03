# Third-party material

This file is information, not legal advice.

## In the `l11-inputs` release (not in git)
| Material | Owner | Note |
|---|---|---|
| Original settings app 8.1.1158 (firmware 1.1.52.6) | JMGO, proprietary | the same file the projector ships; the build also accepts the copy pulled from your own projector |
| Delta of the community modification (`modify.patch`, added files) | its authors, licence unknown, derived from JMGO's app | applied to the original app by `l11/build.sh` |
| Overlay files for the dynamic iris | JMGO | vendor-derived |
| Framework resources (`1.apk`) | Android / device vendor | used by apktool only |

## In git, derived from third-party material
* `l11/patches/**/*.diff`: zero-context diffs; their `-` lines are removed lines of the original app, their `+` lines are ours.
* `l11/patches/deleted-files.txt`: file names of classes of the original app (no content).
* `l11/smali-added/`: hand-written classes, some re-implementing original behaviour.
* `l11/step_english.py` contains one original Chinese UI string as a search key.

## Downloaded at setup time (not stored in git)
| Tool | Licence | Source |
|---|---|---|
| Apktool 3.0.3 | Apache-2.0 | github.com/iBotPeaches/Apktool |
| R8/d8 8.0.40 | BSD-3-Clause | Google Maven |
| android.jar (platform-34-ext7_r03) | Apache-2.0 (AOSP) | dl.google.com |
| zipalign, apksigner, aapt | Apache-2.0 | Debian/Ubuntu packages |
| OpenJDK 17 | GPLv2 + Classpath Exception | Debian/Ubuntu |
