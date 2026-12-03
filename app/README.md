# Settings+ for JMGO KD11CN (clean-room app)

An open-source settings app for the JMGO KD11CN projector. It shows the projector's picture,
light, gaming, 3D and sound settings in English, and unlocks firmware features that the stock
app hides, including the **dynamic iris**.

It contains no vendor code: it talks to the projector's own settings service. See
[`docs/DEVICE_INTERFACE.md`](../docs/DEVICE_INTERFACE.md) for the interface and
[`docs/L11_FEATURES.md`](../docs/L11_FEATURES.md) for what is done and what is still missing.

## Requirements

* JMGO KD11CN, firmware 1.1.52.6 or newer. On any other device the app opens read-only.
* Installing from USB or ADB (unknown sources allowed).

## Install

1. Download the APK from the project's Releases page.
2. Copy it to a USB stick, open it with the projector's file manager and install it.
   Or with ADB: `adb install SettingsPlus-<version>.apk`.
3. Open **Settings+** from the launcher.
4. Optional: to open Settings+ with the remote's settings key, enable
   *Accessibility ▸ Settings+ key* (Automation page has a shortcut).

The original JMGO settings app stays installed and is reachable from *System ▸ Original JMGO settings*.

## Build

```
./setup.sh                    # JDK 17, build tools, android.jar
app/build.sh --keystore my.jks --ks-alias my --out "$PWD/out"   # asks for the key password
app/test/run_tests.sh         # logic tests + MQTT client test
```

* Without `--keystore`, the build signs with a local test key in `app/keys/` and prints a
  warning. Never publish a build signed with that key.
* `--app-id` changes the application id (default `org.settingsplus.kd11cn`).
* If `modules/update/` is present it is compiled in automatically (updates and settings backup).
* Run builds from a normal directory: a `noexec` `/tmp` breaks `aapt2`.

## Safety

* Every write checks the model and firmware first, then the setting's own rules
  (for example, the dynamic iris refuses while Contrast Auto is on), then reads the value back.
* The app never writes fan, thermal, laser, protection or iris-motor values.
* Optional features (MQTT, settings key) are off until you turn them on.
