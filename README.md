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
| Settings key on the remote | opens the original app | can open Settings+ instead (optional) |
| Updates | n/a | one command, with a settings backup first |

Projection (keystone, focus, zoom, gimbal), Wi-Fi, Bluetooth and the other system pages are not duplicated. Settings+ opens the original app or the Android page for them. MQTT, the Settings key shortcut and the automatic update check are **off** until you turn them on.

Full list, including what is not available yet: [docs/FEATURES.md](docs/FEATURES.md).

## What you need

* A JMGO N5S Ultra Max, Chinese version (model **KD11CN**), with firmware **1.1.52.6**. The installer checks both.
* A computer (Linux, macOS, or Windows with WSL) on the same network as the projector, with `git` and [adb (Android platform-tools)](https://developer.android.com/tools/releases/platform-tools).

## Install (one command, about 5 minutes)

1. On the projector, enable **network debugging** (ADB) in the developer options and note the projector's IP address.
2. On the computer:
   ```sh
   git clone <this repository URL> settingsplus
   cd settingsplus
   ./settingsplus.sh 192.168.x.y
   ```
3. The first time, accept the "Allow debugging?" prompt on the projector screen.

What the script does:

1. Connects to the projector and checks the model and firmware.
2. Copies the original settings app from the projector to your computer, to check that its version is compatible. The copy is only read and never leaves your computer. The original app stays installed and untouched.
3. Installs the build tools the first time it runs.
4. Builds Settings+ on your computer and signs it with your own personal key. The key is created in `~/.settingsplus/`. **Back up that folder.**
5. Installs Settings+ next to the original app.
6. Grants the permissions Settings+ needs.

Then open **Settings+** from the projector's app list.

To see what the script would do without changing anything, run `./settingsplus.sh 192.168.x.y --check`.

## Updating

```sh
./settingsplus.sh 192.168.x.y --update
```

This downloads the latest release of Settings+ into the folder, saves your settings to `backups/` on the computer, rebuilds the app and installs it over the old one. Android keeps your settings. If you want to know when a new version is out, turn on the daily check in *System ▸ Updates & backup* in Settings+. It only tells you that a new version exists and never installs anything by itself.

## Backing up and restoring settings

* `./settingsplus.sh 192.168.x.y --backup` saves the app's settings into `backups/`.
* `./settingsplus.sh 192.168.x.y --restore backups/settings-….properties` puts them back.
* On the projector, *System ▸ Updates & backup* keeps the last 5 backups.

Backups are plain text and never include passwords. After restoring on a fresh install, enter your MQTT password again.

## Removing it

Uninstall **Settings+** from the projector's app settings, or run `adb uninstall org.settingsplus.kd11cn`. The original settings app is not affected.

## Troubleshooting

| Problem | What to do |
|---|---|
| "cannot connect" | Check the IP address and that network debugging is on, then accept the prompt on the projector. |
| "signed with ANOTHER key" | Settings+ was installed from another computer, or `~/.settingsplus/` was lost. Type `UNINSTALL` when asked: the script backs up your settings, reinstalls the app and restores them. |
| An option has no effect | Some options depend on the input signal (3D, VRR). The firmware may refuse them, and Settings+ then shows a message. |
| Something went wrong | [Open an issue](../../issues) with the script output and `adb logcat -d -s SettingsPlusUpdate AutoRestore GamingMode`. |

## For developers

* App source and build: `app/`, plus the device interface notes in [docs/DEVICE_INTERFACE.md](docs/DEVICE_INTERFACE.md).
* Update and backup module: [modules/update/README.md](modules/update/README.md). Releases: [docs/RELEASING.md](docs/RELEASING.md).
* The earlier patch-based build (L-series, kept for reference): [docs/PATCH-BUILD.md](docs/PATCH-BUILD.md).

## Credits and sources

* Settings+ is a new app. It is inspired by the community "Settings+" modification of the original settings app (by Avlaak and rrrr44, testing by Yurilla) and contains none of its code.
* The projector's interfaces were documented by studying the original settings app and the firmware. No JMGO code, resource or file is included in this repository.
* Home Assistant integration follows the [MQTT discovery](https://www.home-assistant.io/integrations/mqtt/#mqtt-discovery) format.
* JMGO is a trademark of its owner and is used only to name the compatible projector. Details: [NOTICE](NOTICE), [THIRD_PARTY.md](THIRD_PARTY.md).

## License

Apache License 2.0 ([LICENSE](LICENSE)). The original JMGO software and firmware are not covered by it.
