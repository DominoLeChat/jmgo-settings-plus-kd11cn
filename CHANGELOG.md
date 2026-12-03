# Changelog

Evidence: **P** proved by reading code/firmware · **C** compiled and checked offline · **T** tested on the projector. "to test" otherwise.

## Releases (L11 line, `l11/VERSION`)
* 1.0.0-l11-alpha.3 (3872): repository reorganised around `install-l11.sh` (build from your projector by default, `--release` for the ready-made APK); only the L11 line remains.
* 1.0.0-l11-alpha.2 (3871): the installer turns on L11's own settings-key accessibility service.
* 1.0.0-l11-alpha.1 (3870): L11 rebuilt 1:1 from the projector's own settings app (checkpoints), plus the in-app updater and backup. C; to test.

## Features of the L-series (L11 = versionCode 3862, the tested base of this line)
| Version | Change | Evidence |
|---|---|---|
| L1 (3852) | English UI, France weather, iris groups, MEMC Extreme Speed, stand-alone Region Guard activity | T |
| L2 (3853) | **AutoRestore** of AI Dynamic Black Level (the firmware switches it off on VRR / high refresh rate / low latency and never back on) | T |
| L3–L4 (3854–3855) | **Gaming mode** key action; OFF order VRR → HFR → ALLM → low latency with verified retries | P, C |
| L5–L10 (3856–3861) | **MQTT 3.1.1 + Home Assistant** module (discovery, states, commands, events), menu and dialog fixes; no new permission | JVM test 9/9, C |
| L11 (3862) | **Frame Packing (Blu-ray 3D)** restored | P, C; to test |

Static checks on L11 (vs. the original app): link errors 113 / 0 new, type errors 160 / 0 new, manifest 36 components / 0 missing, permissions identical, switch tables 65 / 0 defects, resources 2 and assets 2 pre-existing. Earlier history (K1–K6) is in the git history.
