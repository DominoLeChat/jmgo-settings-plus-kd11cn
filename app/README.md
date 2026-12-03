# Settings+ for JMGO KD11CN

An open-source companion to the projector's own settings app. The original JMGO settings app is a system
app and stays installed; Settings+ is installed next to it. It shows the picture, light, gaming, 3D and
sound settings in English, and unlocks firmware features that the original app hides on the KD11CN,
including the **dynamic iris**.

It contains no code, resources or text from the original app: it talks to the projector's settings
service directly. See [`docs/FEATURES.md`](../docs/FEATURES.md) for the full list and
[`docs/DEVICE_INTERFACE.md`](../docs/DEVICE_INTERFACE.md) for the interface.

## Requirements

* JMGO KD11CN, firmware 1.1.52.6 or newer. On any other device the app opens read-only.
* A computer with `adb`, and network debugging enabled on the projector.

## Install

Use the one-command installer described in the main README: it connects to the projector, checks the
model and firmware, builds the app with your own key, installs it and applies the permissions.

The original JMGO settings stay reachable from *System ▸ Original JMGO settings*.

## Build by hand

```
./setup.sh                                    # JDK 17, build tools, android.jar
app/build.sh --keystore my.jks --ks-alias my --ks-pass env:MY_KS_PASS --out "$PWD/out"
adb install -r out/SettingsPlus-<version>.apk
# then run each line of app/permissions.txt with `adb shell`, {pkg} = org.settingsplus.kd11cn
app/test/run_tests.sh                         # logic tests + MQTT client test
```

| Option | Meaning |
|---|---|
| `--keystore`, `--ks-alias`, `--ks-pass` | Your signing key. `--ks-pass` takes `env:VAR` or `file:PATH`; without it apksigner asks. Keep the key safe: an update signed with another key needs an uninstall, which erases the app's settings. |
| (no `--keystore`) | Signs with a local test key in `app/keys/` and prints a warning. Never publish such a build. |
| `--stock FILE` | Optional. Checks that FILE is the projector's original settings APK and records its version in `<out>/stock-info.txt`. Nothing is copied from it. |
| `--app-id` | Application id, default `org.settingsplus.kd11cn`. |
| `--no-update-module` | Leaves out `modules/update` (updates and settings backup). |

Run builds from a normal directory: a `noexec` `/tmp` breaks `aapt2`.

## Safety

* Every write checks the model and firmware first, then the setting's own rules (for example, the dynamic
  iris refuses while Contrast Auto is on), then reads the value back.
* Settings+ never writes fan, thermal, laser, protection or iris-motor values.
* Optional features (MQTT, settings key) are off until you turn them on.
