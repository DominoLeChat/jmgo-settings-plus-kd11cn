# Changelog (K1 → L11)

Evidence legend — **P** proved by reading code/firmware · **C** compiled, signed, static checks passed · **T** tested on the device by the maintainer (only where stated) · "to test" otherwise.
Reference SHA-256 of the maintainer's test-signed APKs are **not** published: any APK you build is signed with *your* key and has a different hash. Fill `RELEASE_TEMPLATE.md` for source archives.

Earlier line (firmware 1.1.31.25, 1.18 base, not covered by this repo's patches): A English UI · C Frame Packing (3D) · D weather keyboard · E Color Range visible (validated) · F1 no IME keyboard/donation (validated) · G1 DBL boot sync + audit (no thermal writes) · H1 diagnostics · I1 port of the vendor 8.1.1158 settings (dynamic iris excluded).

| Version | versionCode | Base | Change | Evidence |
|---|---|---|---|---|
| K1 | 3841 | Russian v1.19 beta | Full English build; Russian keyboard and donation removed; France weather (Open-Meteo), Latin city keyboard | C; to test |
| K2 | 3842 | K1 | HDR size/gain, DV gain, MEMC, CCT/Duv, Contrast Auto, experimental dynamic iris, AI positioning, Region Guard hardening; OTA guard removed, GitHub updater neutralised; firmware gate ≥ 1.1.52.6 | C; crashed on device |
| K3 | 3843 | K2 | Fix K2 crash (LifecycleDialog from K1; lambdas without `getTAG`). Rule: a class and all its `$` / lambda classes come from the same version | C; ClassCastException on device |
| K4 | 3844 | K1 + vendor groups | Fix mixed obfuscated short-class versions; collisions renamed `*_n4`; checker tools | C; to test |
| K5 | 3845 | K4 | Root cause: `SafePictureManagerImpl.getString/setString` stubs → 0x561/0x564/0x585 routed through the OEM sound binder; `lensAuto.json`; `SafeNum` | T: iris, DV size/gain, HDR OK |
| K6 | 3846 | K5 | `packed-switch` on view ids → `sparse-switch` (3 tables) after resource merge; 0x584 routing; MEMC log; Region Guard traces. Kept as fallback | C; to test |
| L1 | 3852 | community hotfix "1.19-hotfix-en9" (new base) | Forced English; removals (Russian keyboard, donation, OTA guard, GitHub, `REQUEST_INSTALL`, Protection menu); France weather; `SafeNum`; iris groups; MEMC Extreme Speed; stand-alone Region Guard activity | T: OK |
| L2 | 3853 | L1 | **AutoRestore** for AI DBL 2.0 (firmware switches it off on VRR/HFR/low latency and never switches it back) | P, C; T: OK |
| L3 | 3854 | L2 | "ON (paused)" AI DBL icon; **Gaming mode** ON/OFF key action | P, C; to test |
| L4 | 3855 | L3 | Gaming OFF order fixed (VRR → HFR → ALLM → low-latency; 3 verified retries) | P, C; to test |
| L5-B…G | 3856 | L4 | **MQTT 3.1.1 + Home Assistant** module in stages B–G (menu, client, discovery/LWT, thermal read-only, states, commands level 1–3, events). No new permission | JVM test 9/9, C; to test end to end |
| L6 | 3857 | L5-G | MQTT menu: scrolling like other System pages; Advanced sub-menu | C; regression found by maintainer (focus) |
| L7 | 3858 | L6 | Focus on Advanced page (fixed the wrong page) | C; regression found |
| L8 | 3859 | L7 | Focus on the main MQTT page and Advanced, with post-attach check | C; to test |
| L9 | 3860 | L8 | "Allow control from MQTT" ON by default; centred dialog text | C; to test |
| L10 | 3861 | L9 | MQTT input dialogs use the stock `dialog_common` look (rounded, centred, visible focus) | C; to test |
| L11 | 3862 | L10 | **Frame Packing (Blu-ray 3D)** restored (patch C re-ported to 1.19 code; first faulty version was K1) | P, C; to test |

## Unreleased
* Public English `README.md`: Settings+ is described as a companion to the original Chinese system settings app. The technical README of the patch-based build moved to `docs/PATCH-BUILD.md`.
* In-app updates without a computer, with **stable** and **alpha** channels (`modules/update/`). The app downloads the update, checks size, SHA-256, package, version and signer, backs up the settings and installs through Android's own confirmation. Settings backup and restore never include secrets. Evidence: JVM tests 33/33, Android classes type-checked against API 28; to test on the device.
* `.github/workflows/release.yml` and `scripts/make_channel_file.sh`: pushing a tag `vX.Y.Z[-alpha.N]` builds, signs with the project key (repository secrets), publishes the release and updates the channel files. Not run yet: it needs the secrets.
* 1.0.0-alpha.1 (4000): first signed release; its alpha channel file had `package=14` (the channel script read the wrong `name=` field from aapt) and is replaced by 1.0.0-alpha.2.
* 1.0.0-alpha.2 (4001): same app; channel file fixed (`scripts/make_channel_file.sh` reads `package: name=` and checks it); `app/build.sh` no longer overwrites a caller's `KS_PASS`.
* 1.0.0-alpha.3 (4002): parity with L11 for opening the app. The menu is a panel on the left drawn over the picture (overlay window, as L11's `LifecycleDialog`; the app in front keeps running), dimmed background except on the picture and light pages, white focus, panel opacity setting. The remote's settings key opens it and closes it again; long press opens the original settings (as L11's default). The original quick menu is closed if it still shows up. The installer turns on the remote keys service (added to the services already enabled, `--no-settings-key` to skip) and the app puts it back at start if something removed it, unless the user turned it off. Evidence: P (L11 manifest and smali read), C, JVM and installer tests; to test on the device (overlay focus, key interception with the firmware's own key service).
* `settingsplus.sh`: first installation from a computer (latest stable release by default, `--alpha`, `--check`, `--backup`, `--restore`, `--build` for a personal build). Evidence: fake-device tests; to test on the device.

Static checks on L11 (vs. base): link errors 113 / 0 new, type errors 160 / 0 new, manifest 36 components / 0 missing, permissions identical, switch tables 65 / 0 defects, resources 2 and assets 2 pre-existing.
Reproducibility of L11 from this repo: see `l11/README.md`.

## L11 line (patched original settings app)
* 1.0.0-l11-alpha.1 (3870): L11 rebuilt 1:1 from the projector's own settings app (checkpoints), plus the in-app updater and backup.
* 1.0.0-l11-alpha.2 (3871): the installer turns on L11's own settings-key accessibility service (`com.jmgo.setting.recovery.SettingsButtonAccessibilityService`) so the remote's settings key works right after install; obsolete files of the earlier approaches removed.
