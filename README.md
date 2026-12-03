# Settings+ for JMGO KD11CN

**An English settings app for the Chinese-market JMGO N5S Ultra Max projector (model code KD11CN), with the firmware features the stock menu hides.**

The projector ships with a settings app in Chinese only. Settings+ installs next to it (the original app is not removed) and gives you the same menus in English, plus a few extras: a one-key Gaming mode, Frame Packing for Blu-ray 3D, dynamic iris control, automatic recovery of AI Dynamic Black Level, and Home Assistant integration over MQTT.

> **Not affiliated with JMGO.** Settings+ changes settings of your projector through the same system services as the original app. It writes no fan, thermal, laser or protection value and does not touch the firmware. You use it at your own risk, without warranty (see [LICENSE](LICENSE)).

## Project status

| | |
|---|---|
| Patch-based build (L11, versionCode 3862) | works on the maintainer's projector; you build it yourself from a base APK you already own, see [docs/PATCH-BUILD.md](docs/PATCH-BUILD.md) |
| Open-source app | **in progress**: a rewrite without proprietary code, so that a ready-made APK can be published here |
| Ready-to-install APK in [Releases](../../releases) | not yet; the update system below is ready for it |

Until the first release, the "Install" steps below describe how things will work. Everything else on this page applies to both.

## What it does

| Feature | Where | What you get |
|---|---|---|
| English interface | everywhere | every menu and message in English |
| Gaming mode | key-mapping list, MQTT | one action turns on VRR, high refresh rate, ALLM and low-latency mode, in the order the firmware accepts, and turns them off again cleanly |
| AI Dynamic Black Level "AutoRestore" | background | the firmware switches AI DBL off when VRR, high refresh rate or low latency is used and never turns it back on; Settings+ turns it back on once those modes are off, unless you switched it off yourself |
| Frame Packing (Blu-ray 3D) | Video ▸ 3D | the 3D format hidden by the stock menu |
| Dynamic iris | Video | the iris/aperture options the firmware supports (in the maintainer's build today; being rewritten for the open-source app) |
| Extreme Speed MEMC | Video | the extra motion-smoothing level |
| MQTT / Home Assistant | System ▸ MQTT | about 55 sensors and controls (power, input, picture mode, temperatures, fan speed read-only…) discovered automatically by Home Assistant |
| Weather | home screen | Open-Meteo forecast with a Latin keyboard for city names |
| Updates & backup | System ▸ Updates & backup | checks GitHub for a new version, backs up your settings, then installs after you confirm (open-source app) |

Optional features are **off** until you turn them on (MQTT, hardware control from MQTT, automatic update check).

## Requirements

* JMGO N5S Ultra Max, Chinese version, model **KD11CN**, firmware **1.1.52.6** (Settings+ checks both and refuses other models).
* For the computer method: a PC or Mac with [adb](https://developer.android.com/tools/releases/platform-tools) and the projector on the same network.

Other JMGO models and firmware versions are not supported.

## Install (about 5 minutes)

**With a computer (recommended, also backs up your settings on later updates)**

1. On the projector, turn on network debugging (ADB over network) in the developer options, and note its IP address.
2. On the computer:
   ```sh
   git clone https://github.com/<owner>/<repo>.git settingsplus && cd settingsplus
   ./update.sh 192.168.x.y --check     # read-only: shows what would be installed
   ./update.sh 192.168.x.y             # downloads, verifies, asks, installs
   ```
   Accept the "Allow USB debugging?" prompt on the projector the first time.

**Without a computer**

1. Download `JMGO-SettingsPlus-<version>.apk` from [Releases](../../releases) onto a USB stick.
2. Open it with the projector's file manager and accept the installation.

Then open **Settings+** from the app list and grant the permissions it asks for.

## Updating

Updates are semi-automatic: Settings+ never installs anything without you.

* **On the projector:** *System ▸ Updates & backup ▸ Check for updates*, then *Download and back up*, then *Install update*. Android asks you to confirm. If you tick *Check automatically once a day*, Settings+ only tells you when a new version exists.
* **From a computer:** run `./update.sh <projector IP>` again. It saves a copy of your settings in `backups/` on the computer before installing.

Every download is checked before installation: version number, model and firmware, exact size, SHA-256 checksum and signing key. Android keeps your settings when it updates an app in place.

## Backing up and restoring settings

Settings+ keeps the last 5 backups on the projector and makes one before each update. You can also:

* back up or restore from *System ▸ Updates & backup*;
* save a backup on your computer: `./update.sh <IP> --backup-only`;
* put a backup back after a reinstall: `./update.sh <IP> --restore backups/settings-….properties`.

Backups are plain text files. Passwords are never included: after a restore on a fresh install, type your MQTT password again.

## Going back or removing it

* **Previous version:** Android does not install an older version over a newer one. Save your settings (`./update.sh <IP> --backup-only`), uninstall, install the older APK from Releases, then restore (`--restore`).
* **Remove:** `adb uninstall com.jmgo.setting.clone`, or uninstall from the projector's app settings. The original JMGO settings app was never touched and keeps working.

## Troubleshooting

| Problem | What to do |
|---|---|
| `update.sh` cannot connect | check the IP, that network debugging is on, and accept the prompt on the projector |
| "signed with another key" | you have a build from another source; back up, uninstall, install, restore (commands above) |
| An option has no effect | some options depend on the input signal (3D, VRR); the firmware may refuse them and Settings+ shows a message |
| Something broke after an update | go back to the previous version (see above) and [open an issue](../../issues) with the output of `adb logcat -d -s SettingsPlusUpdate AutoRestore GamingMode` |

## For developers

* Building and checks: [docs/PATCH-BUILD.md](docs/PATCH-BUILD.md), [docs/BUILD.md](docs/BUILD.md), [CLAUDE.md](CLAUDE.md).
* Update and backup module: [modules/update/README.md](modules/update/README.md). Publishing a release: [docs/RELEASING.md](docs/RELEASING.md).
* Version history: [CHANGELOG.md](CHANGELOG.md).

## Credits and sources

* Based on the community "Settings+" modification of JMGO's settings app (credited in the app: Avlaak and rrrr44, testing by Yurilla).
* Weather data: [Open-Meteo](https://open-meteo.com/) (CC BY 4.0).
* Home Assistant integration follows the [MQTT discovery](https://www.home-assistant.io/integrations/mqtt/#mqtt-discovery) format.
* Build tools: [Apktool](https://apktool.org/), Android SDK build tools, OpenJDK.
* JMGO is a trademark of its owner, used only to name the compatible projector. Details: [NOTICE](NOTICE), [THIRD_PARTY.md](THIRD_PARTY.md).

## License

Apache License 2.0 for the code in this repository ([LICENSE](LICENSE)). The stock JMGO software and firmware are not part of it.

Français : [README.fr.md](README.fr.md) (build technique)
