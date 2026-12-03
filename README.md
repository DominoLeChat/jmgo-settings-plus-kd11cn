# Settings+ for JMGO KD11CN

**An English settings app for the Chinese-market JMGO N5S Ultra Max projector (model KD11CN). It also unlocks firmware features that the original menu hides.**

The projector's own settings app is a Chinese-only system app. Settings+ is an extra app that you install alongside it. The original app stays installed and keeps working, and Settings+ never modifies or replaces it. Settings+ talks to the same projector services, shows every setting in English, and adds the options the firmware supports but the original menu leaves out.

> **Not affiliated with JMGO.** Settings+ writes no fan, thermal, laser or protection value and does not modify the firmware. Use it at your own risk; there is no warranty (see [LICENSE](LICENSE)).

## What you get compared with the original settings app

| | Original settings app (Chinese) | Settings+ |
|---|---|---|
| Language | Chinese only | English |
| Picture: mode, brightness, contrast, black level, gamma, HDR tone mapping, colour temperature (also in kelvin), gamut, colour tuner, sharpness, noise reduction, AI super resolution, anti-rainbow | yes | yes, in English |
| MEMC motion smoothing | standard levels | standard levels **plus Extreme** |
| Dynamic iris and manual iris position | hidden | **yes** |
| AI Dynamic Black Level, dynamic iris | turned off by the firmware when VRR, high refresh rate or low latency is used, and never turned back on | **AutoRestore** turns them back on when those modes end, unless you switched them off yourself (on by default, can be turned off) |
| HDR and Dolby Vision screen size and gain, tint (Duv) | hidden | **yes** |
| Contrast Auto | yes | yes, with a clear message when it conflicts with the dynamic iris |
| Gaming: VRR, ALLM, high refresh rate, low latency | separate settings | the same settings, plus a **one-key Gaming mode** that switches them in the order the firmware accepts |
| 3D | Frame Packing hidden | side by side, top/bottom **and Frame Packing (Blu-ray 3D)** |
| Sound mode, surround, bass, treble, balance; HDMI CEC and ARC | yes | yes, in English |
| Home Assistant | no | **MQTT with automatic discovery** (picture, light, gaming, 3D, sound, system), off by default |
| Save and restore your picture settings | no | **yes** |
| Settings key on the remote | opens the original quick menu | **opens Settings+** as a panel over the picture (press again to close; long press: original settings). Can be turned off |
| Updates | n/a | **from the app, no computer needed**: stable or alpha channel, settings backed up first |

Projection (keystone, focus, zoom, gimbal), Wi-Fi, Bluetooth and the other system pages are not duplicated. Settings+ opens the original app or the Android page for them. MQTT and the automatic update check are **off** until you turn them on.

Settings+ opens as a panel on the left of the screen, over the video or app in front, which keeps playing. The picture pages leave the picture undimmed so you can judge your changes.

Full list, including what is not available yet: [docs/FEATURES.md](docs/FEATURES.md).

## Settings+ L11: the original settings app, translated and extended

Besides the stand-alone app above, this repository can install **Settings+ L11**: your projector's own settings app (package `com.jmgo.setting.x`, version 8.1.1158) turned into an English app with the extra features, installed as a second app (`com.jmgo.setting.clone`) next to the original, which is never touched. It has everything the stand-alone app lists above and keeps the original app's own pages, including the **dynamic iris**, the overlay panel, the settings key and Region Guard.

* **Ready-made APK, one command:** download `install-l11.sh` from the [latest L11 release](../../releases) (names start with `v…-l11-`) and run `bash install-l11.sh 192.168.x.y` (add `--alpha` for test releases). From a clone, the same is `./settingsplus.sh 192.168.x.y --l11`. It checks model and firmware, installs the signed APK and grants every permission, including *install unknown apps* so that the in-app updater works.
* **Build it yourself from your own projector:** `./settingsplus.sh 192.168.x.y --l11 --build`. The script copies the original settings app from the projector, checks it is the supported version (SHA-256), downloads the build inputs, applies the delta and patches, **checks that the result is identical, file by file, to the tested L11**, signs it with a personal key (`~/.settingsplus/`) and installs it. About 2 minutes after the one-time tool setup (JDK 17 is installed by `./setup.sh`). A build signed with your own key cannot take in-app updates from the releases.
* **Updates and backup:** the L11 build adds an "Updates & backup" icon (stable or alpha channel, settings saved before each update) and `settingsplus.sh --l11 --backup / --restore` on the computer.
* Supported: model KD11CN, firmware 1.1.52.6, original settings app 8.1.1158 only. Details of the build: [l11/](l11/) and [docs/PATCH-BUILD.md](docs/PATCH-BUILD.md).

## What you need

* A JMGO N5S Ultra Max, Chinese version (model **KD11CN**), with firmware **1.1.52.6**. The installer checks both.
* For the first installation only: a computer (Linux, macOS, or Windows with WSL) on the same network, with `git` and [adb (Android platform-tools)](https://developer.android.com/tools/releases/platform-tools). After that, updates are done from the projector.

## Install (once, about 5 minutes)

1. On the projector, enable **network debugging** (ADB) in the developer options and note the projector's IP address.
2. On the computer:
   ```sh
   git clone <this repository URL> settingsplus
   cd settingsplus
   ./settingsplus.sh 192.168.x.y
   ```
   The IP address is enough: the script finds the ADB port by itself, even a random one (this can take up to a minute). If you know the port, you can also type `192.168.x.y:37123`.
3. The first time, accept the "Allow debugging?" prompt on the projector screen.

The script checks the model and firmware, then downloads the latest **stable** release from this repository's [Releases](../../releases). It checks the download's size, SHA-256 and signing key, then installs Settings+ next to the original app, which stays untouched. Finally it grants the permissions Settings+ needs and turns on the Settings+ remote keys service. Then press the **settings key** of the remote (or open Settings+ from the app list). Add `--no-settings-key` to keep the original quick menu on that key.

* `./settingsplus.sh 192.168.x.y --alpha` installs the latest test (alpha) version instead.
* `./settingsplus.sh 192.168.x.y --check` only shows what would happen.

Without a computer, you can also copy `SettingsPlus-<version>.apk` from [Releases](../../releases) to a USB stick and open it with the projector's file manager. Features that need permissions only adb can grant (screensaver, wireless ADB toggle, fine volume, equalizer, MQTT "current app" sensor, staying active in standby) then show "permission missing" until you run `./settingsplus.sh` once. In-app updates keep permissions already granted.

## Updating (from the projector)

Open Settings+ ▸ *System ▸ Updates & backup*:

1. Choose the channel. **Stable** gets tested releases. **Alpha** gets test builds as soon as they are published, and they may contain bugs.
2. Press *Check for updates*, then *Download and back up*. Settings+ downloads the new version, checks its size, SHA-256 checksum and signing key, and saves your settings.
3. Press *Install update* and confirm on Android's screen. The first time, Android asks you to allow Settings+ to install apps.

Your settings are kept. You can turn on *Check automatically once a day*: it only tells you that a new version exists and never installs anything by itself. Updating from the computer also works: run `./settingsplus.sh 192.168.x.y` again.

## Backing up and restoring settings

* On the computer, `./settingsplus.sh 192.168.x.y --backup` saves the app's settings into `backups/`.
* `./settingsplus.sh 192.168.x.y --restore backups/settings-….properties` puts them back.
* On the projector, *System ▸ Updates & backup* has *Back up settings now* and *Restore last backup*, and keeps the last 5 backups. A backup is also made before every update.

Backups are plain text and never include passwords. After restoring on a fresh install, enter your MQTT password again.

## Removing it

Uninstall **Settings+** from the projector's app settings, or run `adb uninstall org.settingsplus.kd11cn`. The original settings app is not affected.

## Troubleshooting

| Problem | What to do |
|---|---|
| "cannot connect" | Check the IP address and that network debugging is on, then accept the prompt on the projector. |
| "signed with ANOTHER key" | The installed Settings+ is a personal build (`--build`), not the official release. Type `UNINSTALL` when asked: the script backs up your settings, installs the release and restores them. |
| Update fails with "Install unknown apps" | Allow it for Settings+ in Android settings ▸ Apps, then press *Install update* again. |
| An option has no effect | Some options depend on the input signal (3D, VRR). The firmware may refuse them, and Settings+ then shows a message. |
| Something went wrong | [Open an issue](../../issues) with the script output and `adb logcat -d -s SettingsPlusUpdate AutoRestore GamingMode`. |

## For developers

* App source and build: `app/`, plus the device interface notes in [docs/DEVICE_INTERFACE.md](docs/DEVICE_INTERFACE.md). `./settingsplus.sh <IP> --build` builds from your folder and signs with a personal key in `~/.settingsplus/` (such a build cannot take in-app updates from the official releases).
* Update and backup module: [modules/update/README.md](modules/update/README.md). Releases: [docs/RELEASING.md](docs/RELEASING.md).
* The earlier patch-based build (L-series, kept for reference): [docs/PATCH-BUILD.md](docs/PATCH-BUILD.md).

## Credits and sources

* Settings+ is a new app. It is inspired by the community "Settings+" modification of the original settings app (by Avlaak and rrrr44, testing by Yurilla) and contains none of its code.
* The projector's interfaces were documented by studying the original settings app and the firmware. The stand-alone app contains no JMGO code. The L11 variant is built from the original settings app and a delta derived from it and from the community modification above (see the notice below).
* Home Assistant integration follows the [MQTT discovery](https://www.home-assistant.io/integrations/mqtt/#mqtt-discovery) format.
* JMGO is a trademark of its owner and is used only to name the compatible projector. Details: [NOTICE](NOTICE), [THIRD_PARTY.md](THIRD_PARTY.md).

## License

Apache License 2.0 ([LICENSE](LICENSE)). The original JMGO software and firmware are not covered by it.

## Legal notice

Unofficial project, not affiliated with or endorsed by JMGO. JMGO and its software, firmware and trademarks belong to their owners. The L11 build inputs contain material derived from JMGO's settings app and from a community modification whose licence is unknown; they remain the property of their owners and are provided for personal use on your own projector, without warranty. If you are a rights holder and want something removed, open an issue and it will be taken down.
