# Quick start

You need: a computer (Linux/macOS/WSL) with `adb`, the projector on the same network with **network debugging enabled**, and the community mod APK `JMGO_SettingsPlus_EN.apk` (SHA-256 `b1140a1b…499d7`) **that you obtained yourself** — it is not distributed here. Nothing proprietary is downloaded by this project.

```
git clone <this repo> && cd jmgo-settings-plus-kd11cn
./setup.sh                                              # JDK, build tools, apktool, r8 (< 5 min)
./install.sh 192.168.x.y --mod /path/JMGO_SettingsPlus_EN.apk --dry-run   # read-only checks first
./install.sh 192.168.x.y --mod /path/JMGO_SettingsPlus_EN.apk             # build, sign with YOUR new key, install
```
What `install.sh` does: connects (`adb connect IP:5555`, optional port as 2nd argument) → refuses anything but model **KD11CN** and firmware **1.1.52.6** (`--force-firmware` at your risk) → pulls your projector's original settings APK into `out/stock/` (identification only) → builds → compares the signer of any installed Settings+ with your key; if different it explains that updating is impossible and that uninstalling **erases its settings**, and requires you to type `UNINSTALL` (the `--yes` flag never confirms this) → `adb install -r`.

**Web page (local, English):** `python3 web/server.py` then open <http://127.0.0.1:8080/>. **Docker:** `docker compose up --build` (page on 127.0.0.1:8080; put your mod APK in `./inputs/`, your key lives in `./keys/` — back it up).

Rollback: reinstall the previous APK built with the same key (`adb install -r`), or `adb uninstall com.jmgo.setting.clone`. See [PATCH-BUILD.md](PATCH-BUILD.md).
Tests without a device: `./test/test_install.sh` (fake adb), `./test/run_client_test.sh` (MQTT client).
Not tested here: Docker build, the installer against a real projector, `setup.sh` downloads.
