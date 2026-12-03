# Settings+ L11 for the JMGO N5S Ultra Max (KD11CN)

**An English version of the Chinese settings app of the JMGO N5S Ultra Max projector (model KD11CN), with the firmware features the original menu hides, such as the dynamic iris.** One command builds it from your own projector and installs it.

Settings+ L11 is installed next to the original settings app (`com.jmgo.setting.x`), which stays untouched. It is built on your computer from the original app that is already on your projector, using the patches and tools of this repository.

> Unofficial, not affiliated with JMGO. Settings+ writes no fan, thermal, laser or protection value and does not modify the firmware. Use it at your own risk, without warranty.

## What it adds compared with the original app

| | Original settings app (Chinese) | Settings+ L11 |
|---|---|---|
| Language | Chinese only | English |
| Picture: mode, brightness, contrast, black level, gamma, HDR tone mapping, colour temperature (also in kelvin), gamut, colour tuner, sharpness, noise reduction, AI super resolution, anti-rainbow | yes | yes, in English |
| MEMC motion smoothing | standard levels | standard levels **plus Extreme** |
| Dynamic iris and manual iris position | hidden | **yes** |
| AI Dynamic Black Level, dynamic iris | turned off by the firmware when VRR, high refresh rate or low latency is used, and never turned back on | **AutoRestore** turns them back on when those modes end, unless you switched them off yourself |
| HDR and Dolby Vision screen size and gain, tint (Duv) | hidden | **yes** |
| Gaming: VRR, ALLM, high refresh rate, low latency | separate settings | the same settings, plus a **one-key Gaming mode** that switches them in the order the firmware accepts |
| 3D | Frame Packing hidden | side by side, top/bottom **and Frame Packing (Blu-ray 3D)** |
| Home Assistant | no | **MQTT with automatic discovery** (picture, light, gaming, 3D, sound, system), off by default |
| Weather | China only | also Europe (city search with a Latin keyboard) |
| Settings key on the remote | opens the original quick menu | opens the Settings+ panel over the picture |
| Updates and backup | no | **in-app updates** (stable or alpha channel) and **settings backup and restore** |

Optional features (MQTT, automatic update check) are off until you turn them on.

## What you need

* A JMGO N5S Ultra Max, Chinese version (model **KD11CN**), firmware **1.1.52.6**. The script checks both and refuses anything else.
* The projector's **network debugging** (ADB) turned on, and its IP address.
* A computer (Linux, macOS, or Windows with WSL) on the same network, with `git` and [adb (Android platform-tools)](https://developer.android.com/tools/releases/platform-tools).

## Install

```sh
git clone https://github.com/DominoLeChat/jmgo-settings-plus-kd11cn settingsplus
cd settingsplus
./install-l11.sh 192.168.x.y
```

Replace `192.168.x.y` with the projector's IP address (`192.168.x.y:port` also works). The script finds the ADB port by itself, even a random one. The first time, accept the "Allow debugging?" prompt on the projector. Then it:

1. checks the model and firmware;
2. copies the original settings app from your projector (read only) and checks it is the supported version;
3. installs the build tools once (JDK 17, apktool, … about 5 minutes) and downloads the build inputs of this repository's `l11-inputs` release;
4. builds Settings+ L11 (about 2 minutes) and **checks that the result is identical, file by file, to the tested L11**;
5. signs it with a personal key created in `~/.settingsplus/` (back that folder up), installs it and grants every permission, including *install unknown apps* and the accessibility service of the settings key.

Then press the **settings key** of the remote, or open Settings+ from the app list.

**Without a build:** `./install-l11.sh 192.168.x.y --release` installs the ready-made, signed APK of the latest [release](../../releases) (add `--alpha` for test versions). Each release also carries `install-l11.sh`, which fetches everything by itself: `bash install-l11.sh 192.168.x.y --release`.

Other options: `--check` (read-only), `--backup`, `--restore FILE`, `--update` (refresh this folder to the latest release first), `--no-settings-key`, `--force-firmware` (other firmware, at your own risk).

## Updating

Open **Settings+ updates & backup** from the app list: choose the channel (**stable** or **alpha**), *Check for updates*, *Download and back up*, then *Install update* and confirm on Android's screen. Your settings are backed up first. Nothing installs by itself.

In-app updates work for the signed release APK (`--release`). A build made on your computer is signed with your own key, which Android refuses to update from a release: update it by running `./install-l11.sh` again.

## Backing up and restoring settings

* `./install-l11.sh 192.168.x.y --backup` saves the app's settings into `backups/`; `--restore backups/settings-….properties` puts them back.
* In the app, *Updates & backup* has *Back up settings now* and *Restore last backup* (last 5 kept). A backup is also made before every update and every reinstall.

Backups are plain text and never include passwords.

## Removing it

Uninstall **Settings+** (`com.jmgo.setting.clone`) from the projector's app settings, or run `adb uninstall com.jmgo.setting.clone`. The original settings app is not affected.

## Troubleshooting

| Problem | What to do |
|---|---|
| "cannot connect" | Check the IP address and that network debugging is on, then accept the prompt on the projector. |
| "signed with ANOTHER key" | A build made on your computer and a release APK use different keys. Type `UNINSTALL` when asked: the script backs up your settings, installs the other one and restores them. |
| Build stops at a checkpoint | The original settings app is not the supported version, or the inputs are damaged. Nothing was installed. |
| The settings key still opens the original menu | Check *Accessibility* in Android settings: the Settings+ service must be on (run the script again, without `--no-settings-key`). |
| Update fails with "Install unknown apps" | Run `./install-l11.sh 192.168.x.y --release` again: it grants that permission. |
| Something else | [Open an issue](../../issues) with the script output. |

## For developers

* `install-l11.sh`: the single entry script (adb, build, install, permissions, backup/restore).
* `l11/`: the generator. `build.sh` runs the whole build with its checks, `apply.sh` applies our patches and builds the APK, `patches/`, `smali-added/`, `src/java` (MQTT) are our changes, `updater/` is the in-app updater and backup, `permissions.txt` the adb permissions, `VERSION` the version of the release line. See [l11/README.md](l11/README.md).
* `tools/`: JDK 17 pin, build helpers, static checks. `setup.sh` installs the tools. `test/`: offline tests (`test/test_install.sh` with a fake adb, `test/run_client_test.sh`, `l11/updater/test/run_update_test.sh`).
* Releases are built, checked and signed by GitHub Actions: [docs/RELEASING.md](docs/RELEASING.md). Projector interfaces: [docs/DEVICE_INTERFACE.md](docs/DEVICE_INTERFACE.md).

## Credits and sources

* Based on the original JMGO settings app of the projector and on the community "Settings+" modification of it (Avlaak, rrrr44; testing by Yurilla).
* Built with [Apktool](https://github.com/iBotPeaches/Apktool) and Google's R8/d8 and Android build tools. The Home Assistant integration follows the [MQTT discovery](https://www.home-assistant.io/integrations/mqtt/#mqtt-discovery) format.
* Our own code is under the Apache License 2.0 ([LICENSE](LICENSE)); see [NOTICE](NOTICE) and [THIRD_PARTY.md](THIRD_PARTY.md).

## Legal notice

Unofficial project, not affiliated with or endorsed by JMGO. JMGO and its software, firmware and trademarks belong to their owners. The build inputs of the `l11-inputs` release contain material derived from JMGO's settings app and from a community modification whose licence is unknown; they remain the property of their owners and are provided for personal use on your own projector, without warranty. If you are a rights holder and want something removed, open an issue and it will be taken down.
