# CLAUDE.md — working on JMGO Settings+ (KD11CN) with Claude Code (web or CLI)

## What this repo is
Patches + own code for the JMGO KD11CN settings app. **No vendor or third-party code is stored here** (no smali/resources/assets of the base app, no APK). The only inputs you may need and do not have: the base APK (SHA-256 in `apply.sh`) and, for the full build, a private overlay. In a web session you usually have neither: you can work on `src/java`, `test/`, `smali-added/`, `patches/`, `scripts/`, docs; you **cannot** build the APK or run the full checks. Say so instead of guessing.

## Environment
* **JDK 17 only**, enforced by `tools/jdk17.sh` (sourced by every script that runs Java; stops if java/javac ≠ 17, no fallback). JDK ≥19 changes `Float.toString`, so apktool writes different float comments in smali (e.g. `# 3.3229018E9f` vs `# 3.32290176E9f`) and the decoded tree no longer matches; d8 8.0.40 also crashes on JDK 21 javac output. Cloud containers often ship JDK 21 by default: always run `./setup.sh`. See docs/PATCH-BUILD.md "Why JDK 17".
* `./setup.sh` (< 5 min): JDK 17 (installed even if another JDK exists, set via update-alternatives), zipalign, apksigner, aapt, apktool 3.0.3, r8 8.0.40, android.jar 34 (SHA-256 verified).
* **Network domains to allow:** `deb.debian.org` (or `archive.ubuntu.com`), `github.com`, `objects.githubusercontent.com`, `release-assets.githubusercontent.com`, `dl.google.com`, `maven.google.com`. Nothing else is needed. No device, no adb: the maintainer tests and pastes logs.
* Run builds from a normal directory: apktool executes an extracted `aapt2` from the temp dir (a `noexec` `/tmp` fails with "Permission denied").
* `./test/run_client_test.sh` — JVM test of the MQTT client against a local Python broker (9 checks, must print `ALL PASS`).

## Project rules (do not break)
1. **Do not break anything.** Never modify a delivered file or release; work in a new directory/branch per variant. A new version has a strictly higher `versionCode`; same package `com.jmgo.setting.clone`.
2. **One bug per version.** Fix only the cause you proved; no drive-by changes.
3. **Report format "proved / compiled / to test"**, in the maintainer's language (French for chat), UI strings in English. Say what could not be verified (ART verification of hand-written smali, OEM service behaviour, device focus behaviour).
4. No change to firmware, protections, thresholds, fan, lasers or iris-motor logic; **no thermal/fan writes**. Hardware writes stay behind the model/firmware gate (`FwGate`, `PortabilityHardwareGate`).
5. Optional features default OFF; no automatic activation. Do not touch Region Guard unless asked.
6. Deliver a function only if its screen, assets and inputs are proven present.
7. Always sign with a key the maintainer controls; **never commit a key**, and never create a second key silently (a new key forces uninstall → data loss).
8. No sub-agents, limited budget: targeted work, local scripts, short outputs.
9. Never read, print or persist credentials. Never put the maintainer's name, e-mail, device identifiers, broker address or credentials in code, docs, commits or requests to outside services.

## Method (proven the hard way)
* **Homogeneous class groups:** a class, all its `$` inner classes and lambdas/`ExternalSyntheticLambda`s come from the *same* version. Mixing versions of obfuscated short classes (`z`, `n0`…) caused `ClassCastException`s (K3→K4).
* **Merging resources:** after merging `ids.xml`/`public.xml`, audit every `packed-switch` on view ids — non-consecutive ids silently break them; rewrite as `sparse-switch` (K6).
* Prefer adding classes (`smali-added/`) and one-line hooks over rewriting vendor classes. Java is compiled with `javac -source 8` + `d8` and shipped as one extra `classesN.dex`.
* UI facts: `ConfigItem` rows are built by reflection; Kotlin `Function1/2` via `java.lang.reflect.Proxy`; pages are stacked with `MainLiveData.setOperation(page,false)`; back-focus restored by `findViewById` of the id set on the clicked row; sub-pages must `requestFocus()` on their first row; `ConfigLinearLayout.setPageStyle(orientation, canScroll)` — `canScroll=false` kills focus-follow scrolling.
* Firmware facts: AI DBL is switched off by the *firmware* (event `display.highRefreshRate=true`) and never re-enabled → AutoRestore. HFR cannot be turned off while VRR is on → Gaming-mode OFF order VRR → HFR → ALLM → low-latency. 3D "Frame Packing" sends value 3 (AUTO); the OEM service decides.

## Checks (run after every build, compare with the base, not with absolute numbers)
`scripts/checks/` — all take a decoded APK directory:
| Check | Command | Meaning |
|---|---|---|
| Linking | `python3 -I scripts/checks/verify.py dec 100000` | missing classes/methods/fields (baseline = same run on the base tree; new errors must be 0) |
| Types | `python3 -I scripts/checks/verify_types.py dec 100000` | observer/listener type mismatches |
| Manifest | `python3 -I scripts/checks/verify_manifest.py dec` | every declared component class exists |
| Switch tables | `python3 -I scripts/checks/verify_switch2.py dec <base-tree>` | switch-on-id tables still match the ids |
| Resources | `python3 -I scripts/checks/verify_res.py dec` | unknown ids in layouts/code |
| Assets | `python3 -I scripts/checks/verify_assets.py dec` | assets referenced exist |
| Permissions | `aapt2 dump permissions <apk>` before/after | must be identical unless a change is the point |
Baselines recorded for L11 (maintainer's tree): link 113, types 160, manifest 36 components, switch 65, resources 2, assets 2 — all pre-existing, 0 new. Optional `FWROOT=<decoded framework smali>` improves `verify.py`.

## Version history
See `CHANGELOG.md` (K1, K2…K6, L1…L11). Decisions worth remembering:
* L1 changed the base to the community hotfix; K6 stays as a fallback line.
* Generalising AutoRestore to other options was abandoned by the maintainer; dynamic iris is vendor-ported and kept out of this repo.
* L11: Frame Packing was lost in K1 (rebuild from the Russian v1.19 APK never ported patch C); fixed by lifting the `jmgo.option.3dpage` gate and the focus lock in `ThreeDimensionNewCfg`, plus refusal toast in `ThreeDData`.
* MQTT: plain TCP, QoS 0, one thread `MqttPub`, random persistent 6-hex id, password AES-GCM in Android Keystore.

## Before every push (audit greps — must return nothing)
```
git grep -nIE '[0-9]{1,3}(\.[0-9]{1,3}){3}' -- . ':!LICENSE' ':!test/*'   # IPs (review: 127.0.0.1 in tests only)
git grep -nIiE 'password|passwd|secret|token|keystore|\.jks|testpass|BEGIN (RSA|PRIVATE)' -- . ':!LICENSE'   # review each hit
git grep -nIP '[\x{0400}-\x{04FF}\x{4E00}-\x{9FFF}]'   # Cyrillic/CJK (vendor strings) — must be only the documented `色温` key
git ls-files | grep -Ei '\.(apk|jks|keystore|dex|log|pcap)$'   # nothing
git log --all -p | grep -nIiE 'password|testpass|\.jks|BEGIN (RSA|PRIVATE)'   # history too
```
Also check `AUDIT.md` (maintainer's workspace) for the manual items.

## Commits
Small, one logical change, message says what and why; no personal identifiers. Releases are built and published by `.github/workflows/release*.yml` (see `docs/RELEASING.md`).
