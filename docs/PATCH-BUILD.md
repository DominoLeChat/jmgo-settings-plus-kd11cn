# JMGO Settings+ (KD11CN) — patches, MQTT / Home Assistant module and build scripts

> This page documents the **patch-based build** (L-series, needs a base APK you already have). For what the app does and how to install it, see the [main README](../README.md).

> **Not affiliated with, endorsed by, or supported by JMGO.** This project modifies a *system settings application* of a projector. You do this **at your own risk**; there is **no warranty** of any kind (see `LICENSE`, sections 7 and 8). A faulty build can make menus unusable and may require a recovery procedure to fix. Read [Limits](#limits) and [Rollback](#rollback) first.

**Licence status, stated plainly:** the code in *this* repository (the MQTT client and UI, the added classes, the patches, the scripts, the docs) is under Apache-2.0. The result of running the build is a **derivative of proprietary software** (JMGO's Settings app, via a third-party modification). That derivative is **not** "100 % open source" and **must not be redistributed**. This repository therefore ships **no APK and no vendor/third-party code**; you build the APK yourself from a base APK you already have. See `NOTICE` and `THIRD_PARTY.md`.

Français : [README.fr.md](../README.fr.md)

---

**Quick start:** see [docs/QUICKSTART.md](QUICKSTART.md) (`./setup.sh`, then `./install.sh <IP> --mod <APK>`; local web page and Docker included).

## 1. What this project is

A set of changes for the JMGO KD11CN settings app, shipped as *source patches*, not as binaries:

* an **English-only UI** (all other language packs blanked, English forced);
* **Gaming mode** (one key: VRR + high refresh rate + ALLM + low-latency, in the firmware's accepted order);
* **AI Dynamic Black Level 2.0 "AutoRestore"** (turns AI DBL back on after the firmware switched it off because of VRR / high refresh rate / low latency);
* an **MQTT 3.1.1 client with Home Assistant discovery** (menu *System ▸ MQTT*);
* **Frame Packing (Blu-ray 3D)** entry restored in *Video ▸ 3D*;
* a few removals (Russian keyboard, donation tab, OTA guard, GitHub updater, `REQUEST_INSTALL`, "Protection" menu) and small fixes (weather, Region Guard).

The package name stays `com.jmgo.setting.clone` (it is the same package as the base app, so your build **replaces** it).

## 2. Hardware and firmware

| | |
|---|---|
| Projector | JMGO KD11CN |
| Firmware targeted | **1.1.52.6** (a firmware gate in the code checks model `KD11CN` and a firmware ≥ 1.1.52.6 for the newer features) |
| Earlier firmware | 1.1.31.25 (earlier variants A–I1 were validated on it; this repo's L-series is built for 1.1.52.6) |
| Android side | minSdk 21, targetSdk 28 (inherited from the base) |

Other JMGO models or firmwares: **untested, not supported**. Several hardware writes are guarded by a model/firmware check; do not remove that protection.

## 3. Functions added

| Function | Where | Notes |
|---|---|---|
| English UI | everywhere | `values-en` merged into the default resources; other locales blanked |
| Gaming mode (toggle) | Key-mapping lists ("Gaming mode ON/OFF"), MQTT switch | ON = VRR 1, high refresh 1, ALLM 1, low-latency level 2. OFF order = VRR → HFR → ALLM → low-latency 0 (the firmware refuses HFR off while VRR is on), with up to 3 verified retries. Never writes thermal/fan values |
| AI DBL AutoRestore | Background (App start) | Polls every 1.5 s (read-only), remembers *your* choice, re-enables AI DBL ≈ 3 s after **all** blocking conditions are gone. Never re-enables if you switched it off by hand or turned the iris off; gives up if Contrast Auto was enabled or brightness changed meanwhile. Log tag `AutoRestore` |
| AI DBL "paused" icon | Video page | shows ON (greyed) while a blocking condition holds |
| MQTT / Home Assistant | *System ▸ MQTT* | see §7 |
| Frame Packing (Blu-ray 3D) | *Video ▸ 3D* | entry no longer hidden by `jmgo.option.3dpage` or locked without signal; sends the "AUTO" 3D value; the OEM service decides if it is accepted (a toast tells you if it is refused) |
| Extreme Speed MEMC (DLP 0x3b3) | Video page | availability logic re-implemented after the vendor's behaviour |
| Region Guard | launcher activity | hardened version (kept as is, not modified by this project's later work) |
| Weather | home | Open-Meteo, France-oriented (see `patches/60-weather`), Latin city keyboard |

Default state of optional features: **OFF** (MQTT disabled, "Allow hardware controls" OFF, "Publish sensitive data" OFF). *Allow control from MQTT* is ON by default but has no effect until MQTT itself is enabled.

## 4. Deliberately excluded

* **Thermal / fan / laser / protection thresholds:** the project writes **no** fan, thermal, laser or protection value. MQTT exposes temperatures, fan and laser readings **read-only**. No change to firmware, thresholds or the iris *motor* logic.
* **Dynamic iris menu:** the experimental dynamic-iris pages used in the maintainer's own builds are ported from vendor code. They are **not in this repository** (they are in a private overlay). Without the overlay you get a build **without** that feature set, which is also **not verified** (see §10).
* Updater / OTA: the GitHub updater is neutralised and the OTA guard removed.
* Anything that would need the vendor APK's decoded code to be published.

## 5. Installation, step by step

1. **Get the base APK yourself.** You need `JMGO_SettingsPlus_EN.apk` (version "1.19-hotfix-en9", versionCode 3851) with SHA-256 `b1140a1b4cbf7961da6673a89a8f3ce59994006da9ffb206ee9582566aa499d7`. It is third-party software; this repo cannot provide it. `apply.sh` refuses any other file.
2. `./setup.sh` — installs JDK 17 (**required**, made the system default; see [Why JDK 17](#why-jdk-17)), zipalign, apksigner, aapt, downloads apktool 3.0.3, r8 8.0.40 and android.jar 34 (each SHA-256 verified; < 5 min).
3. `./apply.sh --base /path/JMGO_SettingsPlus_EN.apk [--frameworks DIR] [--overlay DIR]`
   * `--frameworks`: directory with the device framework as apktool's `1.apk` (optional; use if decoding fails on missing framework resources).
   * Output: `out/JMGO_SettingsPlus_<versionCode>.apk`, signed with **your own key** generated into `keys/` on first run (random password in `keys/password.txt`). **Back it up**: with another key you must uninstall first and lose app data.
4. Install: `adb install -r out/JMGO_SettingsPlus_3862.apk`. If a build signed with a different key is already installed, uninstall it first (settings are lost).
5. Grant the permissions the base app asks for (secure settings, overlay, accessibility, notification listener as prompted). The module itself adds **no new permission**.
6. Open the app and test: Video ▸ 3D, the key-mapping list, *System ▸ MQTT*.

## 6. Rollback

* **Quick:** disable *Enable MQTT*; every other feature is passive until used.
* **Previous build:** reinstall the previous APK **built with the same key** (`adb install -r`); no uninstall needed.
* **Clean:** `adb uninstall com.jmgo.setting.clone` (loses all settings; MQTT credentials are in the app's private storage and the Android Keystore).
* Home Assistant keeps retained discovery messages: delete the device in HA or clear retained topics (`mosquitto_pub -t 'homeassistant/+/jmgo_<id>/+/config' -r -n` per topic).
* If the menus become unusable and adb is unreachable: use JMGO's own recovery/reflash procedure (not tested or documented by this project).

## 7. MQTT and Home Assistant

**Menu:** *System ▸ MQTT* (last entry). Main page: Enable MQTT (OFF), Broker host, Port (1883), Username, Password (stored AES-GCM with a key in the Android Keystore), Test connection, Status, *Advanced*. Advanced: Client ID, Topic prefix, HA discovery prefix (`homeassistant`), Publish interval (30 s – 10 min, default 60 s), data-group switches, Allow control from MQTT, Allow hardware controls, Publish sensitive data, module counters.

**Client:** a small MQTT 3.1.1 client (QoS 0, retain, last-will, keep-alive 90 s), single NIO thread `MqttPub`, reconnect back-off 5→10→30→60→300 s with jitter. **Plain TCP only, no TLS** — use it on a trusted LAN or a broker bridge. The topic prefix / client id default to a random persistent 6-hex id (never the serial number).

**Topics:** availability `<prefix>/status` (LWT `offline`, retained) · state `<prefix>/<key>/state` · command `<prefix>/<key>/set` · reply `<prefix>/<key>/result` (`ok`, `busy`, `blocked…`, `invalid`, `out of range`, `denied`, `rate limited`). Discovery: `homeassistant/<type>/jmgo_<id>/<key>/config` (retained), one device "JMGO Projector".

**Entities (≈ 55):**

| Group | Examples |
|---|---|
| State | power, input source/signal/fps, VRR, ALLM, high refresh, low latency, AI DBL, iris, Contrast Auto, picture mode, MEMC, HDR detected/mapping, CCT, Gaming mode, foreground app |
| Thermal (read-only) | system/DMD/lens/laser temperatures, CPU usage/frequency/throttled, fan duty/rpm/mode, laser current, memory, storage, last boot |
| Picture/audio | brightness, contrast (read-only), volume (number), mute, source (select) |
| Automation | AutoRestore memory/pending, Region Guard |
| Network/versions | Wi-Fi RSSI, SSID, BSSID, IP, firmware, DLP version/model, app version |
| Diagnostics | module CPU time, published messages, reconnections, traffic |

Commands (switch/select/number) are created **only** if *Allow control* is on; otherwise they appear as read-only sensors. Hardware controls need *Allow hardware controls*. Exclusions mirror the UI: AI DBL ON is refused while VRR / high refresh / office overlap is active; Contrast Auto and the iris are mutually exclusive. *Publish sensitive data* (SSID, BSSID, IP, foreground app) is OFF by default.

**Home Assistant:** enable the MQTT integration, point it to the same broker, and the device appears via discovery. Retained discovery can be removed from HA.

**Measuring the module's cost** (on the device, via adb): `adb shell top -H -b -n 1 | grep -i MqttPub` (named thread) · `adb shell dumpsys cpuinfo | grep jmgo.setting.clone` · `adb shell dumpsys meminfo com.jmgo.setting.clone` · `adb shell dumpsys alarm | grep -i jmgo` (no alarm expected). The module also publishes its own counters (CPU ms, messages, reconnects, bytes).

## 8. Troubleshooting

| Symptom | Check |
|---|---|
| `apply.sh`: "SHA-256 mismatch" | wrong base APK; you need exactly the file above |
| apktool cannot decode | pass `--frameworks` with the device's framework as `1.apk` |
| `aapt2 … Permission denied` | your temp dir is mounted `noexec`; run from a normal directory (`--out` under your home) |
| Install fails (signature) | an APK signed with another key is installed → uninstall first |
| MQTT "Test connection" fails | host/port/credentials; TLS is not supported; broker must allow your user |
| No entities in HA | same broker, discovery prefix `homeassistant`, retained messages allowed |
| Gaming mode toast "(partial)" | read `adb logcat -d -s GamingMode` (what the firmware refused) |
| AI DBL not coming back | `adb logcat -d -s AutoRestore` (reason it dropped the restore) |
| Menu freezes / crash | `adb logcat -b crash -d`; roll back |

## 9. FAQ

* **Why no APK?** Because it would redistribute proprietary code. Build it yourself.
* **Why a base from a third party?** The work builds on the community hotfix of the vendor app; the exact file is pinned by SHA-256.
* **Will it brick my projector?** It is an app-level change that can be reinstalled; it writes no thermal/fan/laser values. Still: no warranty.
* **Can I use TLS for MQTT?** Not yet.
* **Frame Packing does nothing?** The app sends the "AUTO" 3D value; whether the OEM service maps it to Frame Packing is not verifiable from the app. A toast appears if the system refuses.

## 10. Limits

* Static analysis and on-device testing by the maintainer only; **ART bytecode verification of hand-written smali cannot be checked off-device**.
* Evidence level per feature is in `CHANGELOG.md` ("proved / compiled / to test").
* The build without the private overlay (no iris/aperture files) was **not** compiled or tested; the overlay build was proven to reproduce the maintainer's decoded source tree file for file (see `docs/BUILD.md`).
* MQTT: plain TCP, QoS 0, no persistence while offline.
* Only KD11CN firmware 1.1.52.6 is targeted.

## 11. Building and contributing

* Layout: `src/java` (MQTT client/UI/service, `Ent` entity table), `test/` (JVM test + local mini-broker), `smali-added/` (hand-written classes), `patches/` (zero-context diffs + deletion list), `scripts/` (English step, static checks), `apply.sh`, `setup.sh`, `CLAUDE.md`.
* Tests: `./test/run_client_test.sh` (9 checks against a local Python broker on 127.0.0.1).
* Static checks after a build: see `CLAUDE.md` ("Checks").
* Contributing: one bug per change, never edit delivered output, keep optional features OFF by default, include a "proved / compiled / to test" note. Never commit APKs, keys, logs, decoded trees or vendor text. Run the audit greps in `CLAUDE.md` before every push.

### Why JDK 17

Every script that runs Java (`setup.sh`, `apply.sh`, `install.sh`, `tools/build_java.sh`, `test/run_client_test.sh`, `web/server.py`, the Docker image) uses `tools/jdk17.sh`: it puts JDK 17 first (`JAVA_HOME`, `PATH`, `LC_ALL=C.UTF-8`, `-Dfile.encoding=UTF-8`) and **stops with an error if `java`/`javac` are not version 17**. There is no fallback to another version. `setup.sh` installs `openjdk-17-jdk-headless` (even if another JDK is already present) and makes it the default with `update-alternatives`. Set `JDK17_HOME` if your JDK 17 is installed in an unusual place.

Why not a newer JDK (proven on JDK 21):
* apktool writes float constants as smali *comments* using Java's `Float.toString`, whose output changed in JDK 19 (JDK-4511638). Decoding the same APK with JDK 21 gives `# 3.3229018E9f` where JDK 17 gives `# 3.32290176E9f`. The APK is unchanged, but the decoded tree no longer matches the recorded hashes, so reproducibility checks fail.
* r8/d8 8.0.40 crashes (`NullPointerException`) on the MQTT classes when they are compiled by a JDK 21 `javac`.
* The locale makes no difference (C.UTF-8 and POSIX give identical trees); it is pinned anyway.

## 12. Credits

The base app is a community modification of JMGO's Settings; credits shown in-app: "Settings+ based on work by Avlaak and rrrr44; testing by Yurilla". "JMGO" is a trademark of its owner; it is used here only to identify the product the project is compatible with.
