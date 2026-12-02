# Third-party components and what stays with their owners

This file is information, not legal advice. Items marked **TO SETTLE** need your decision (listed in the maintainer's pre-publication audit).

## Not included (and why)
| Component | Owner / licence | Why it is not in this repo |
|---|---|---|
| JMGO Settings app (all code, resources, assets, `lensAuto.json`, drawables) | JMGO, proprietary | Redistribution right unknown/denied |
| "JMGO Settings+ 1.19-hotfix-en9" base APK | community authors (credited in-app), derived from the JMGO app | derived from proprietary code; no licence found |
| Decoded smali/resources of the above | same | would republish the code |
| Framework resources (`1.apk`) | Android / device vendor | platform files |
| Original Russian mod (v1.18 / v1.19 beta) | its authors | not needed; nothing from it is included |
| Signing keys of the maintainer | maintainer | secrets |

## Downloaded at setup time (not stored in git)
| Tool | Licence | Source |
|---|---|---|
| Apktool 3.0.3 | Apache-2.0 | github.com/iBotPeaches/Apktool |
| r8/d8 8.0.40 | BSD-3-Clause (R8) | Google Maven |
| android.jar (platform-34-ext7_r03) | Apache-2.0 (AOSP) | dl.google.com |
| zipalign, apksigner, aapt | Apache-2.0 | Debian packages |
| OpenJDK 17 | GPLv2 + Classpath Exception | Debian |

## What this repo does contain that is derived from third-party material
1. `patches/**/*.diff`: zero-context diffs. Their `-` lines are verbatim *removed lines of the base app's smali/resources* (a few lines per hunk); their `+` lines are the maintainer's. **TO SETTLE:** whether a few removed lines per hunk is acceptable for you; if not, replace each diff by a script that edits by pattern, or move the diffs to the private repo.
2. `patches/deleted-files.txt`: file names of classes in the base app (no content).
3. `smali-added/`: hand-written classes. `MemcSpeedItem*` re-implements the vendor's availability logic (behaviour, not copied text); `N3GithubUpdater` is a stub with the original class name and method signatures (required by existing callers). **TO SETTLE:** confirm you are comfortable with these.
4. `scripts/step_english.py` contains one original Chinese UI string (`色温`) as a search key.
5. The string "Settings+ based on work by Avlaak and rrrr44; testing by Yurilla" is an attribution; those handles belong to other people. **TO SETTLE:** ask them or keep the credit generic.

## Ownership summary
You own your original code (MQTT client/UI/service, added classes, patches' `+` lines, scripts, docs) and license it under Apache-2.0. You do **not** own, and this project does not license, the JMGO application, its trademarks, the base APK, the firmware, or anything derived wholesale from them. The built APK is therefore **not** "100 % open source".
