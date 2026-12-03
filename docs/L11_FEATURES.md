# L11 feature inventory and gap list

Reference: JMGO Settings+ L11 (versionCode 3862, package `com.jmgo.setting.clone`), firmware 1.1.52.6.
Target: the clean-room app in `app/` (package `org.settingsplus`, default app id `org.settingsplus.kd11cn`).

The new app contains **no vendor or community code**: no smali, resources, assets or strings
from the stock APK, the community mod or the L11 maintainer layer. It talks to the projector
through the documented Binder interface in [`DEVICE_INTERFACE.md`](DEVICE_INTERFACE.md).

Status legend:

| Status | Meaning |
|---|---|
| **Done** | Reimplemented from scratch. Compiled; behaviour on the projector still to test. |
| **Delegated** | The app opens the Android or original JMGO screen that already does it. |
| **Gap** | Not in the new app yet. The reason column says why. |
| **Excluded** | Left out on purpose (project rules: no fan, thermal, laser, protection or firmware writes). |

"Copyrighted code" in the reason column means the feature only works today through code we
cannot ship (vendor library, vendor activity, or the community mod's own code), and a clean
replacement would need new reverse engineering of the interface first.

## 1. Picture (stock pages translated to English)

| L11 feature | Status | Notes |
|---|---|---|
| Picture mode (standard, vivid, movie, game, user...) | Done | key 0xe/0x3f6, arg 0 |
| Brightness, contrast, black level, shadow detail | Done | levels with arg 0 |
| Gamma, HDR tone mapping, HDR status | Done | |
| Colour temperature presets | Done | |
| Colour temperature in kelvin (CCT) | Done | turns auto colour temperature off first |
| Saturation, hue | Done | |
| Colour gamut | Done | |
| Colour tuner (hue/saturation per colour, 14 sliders) | Done | |
| Sharpness, noise reduction, MPEG NR, smooth gradation | Done | |
| MEMC and extreme MEMC | Done | extreme MEMC is a maintainer-layer unlock |
| AI super resolution (AISR) | Done | |
| AI picture engine, anti-rainbow | Done | |
| Duv (green/magenta) | Gap | key 0x585 found, range and side effects unproven |
| 11-point white balance, RGB gains/offsets | Gap | keys partly found, the per-point index protocol is unproven |
| Dolby Vision screen parameters | Gap | uses a vendor string protocol not decoded yet |
| Reset picture mode | Gap | the reset key is not identified |

## 2. Light and iris

| L11 feature | Status | Notes |
|---|---|---|
| AI dynamic black level (AI DBL) | Done | DLP 0x380; blocked while VRR/HFR/low latency is on, as in L11 |
| **Dynamic iris** | Done | DLP key, refuses while Contrast Auto is on (same rule as L11) |
| Iris position (manual) | Done | range read from the device, no motor logic touched |
| Contrast Auto | Done | refuses while dynamic iris is on |
| Dynamic iris files (`lensAuto.json`, iris/aperture tables) | Gap, copyrighted | vendor-ported tables in the private overlay; the new app relies on the firmware's own tables only |

## 3. Gaming and HDMI

| L11 feature | Status | Notes |
|---|---|---|
| Gaming mode (one switch) | Done | same ON/OFF order as L11 (VRR, HFR, ALLM, low latency) |
| VRR, ALLM, high frame rate (HFR) | Done | HFR cannot be turned off while VRR is on |
| Low latency mode and level, streaming low latency | Done | |
| HDMI CEC, ARC | Done | |
| Input signal info (resolution, frame rate, lock) | Done | |
| EDID version, HDMI colour range | Gap | keys not proven |

## 4. 3D

| L11 feature | Status | Notes |
|---|---|---|
| 3D mode (off, side by side, top/bottom, frame packing) | Done | frame packing sends value 3; the firmware decides and the app shows its refusal |
| Left/right swap, BD3D source | Done | |

## 5. Sound

| L11 feature | Status | Notes |
|---|---|---|
| Sound mode, surround, bass, treble, balance | Done | |
| Android sound output, volume | Delegated | opens Android sound settings |
| EQ bands, sound profiles (community mod) | Gap, copyrighted | community code; EQ band keys not proven |
| Fine volume steps (community mod) | Gap, copyrighted | community code |

## 6. Automation (maintainer layer)

| L11 feature | Status | Notes |
|---|---|---|
| AutoRestore of AI DBL and iris after the firmware switches them off | Done | own background service, default ON as in L11, can be turned off |
| "Paused" state shown on the row | Done | |
| Settings key opens Settings+ | Done | accessibility service, off until the user enables it |
| MQTT / Home Assistant (picture, light, gaming, 3D, sound, system) | Done | own client, same design as L11 (plain TCP, QoS 0, password in Android Keystore); default OFF |
| MQTT thermal and fan entities ("Monitor") | Excluded | project rule: no thermal/fan reads published or writes |
| MQTT region guard, source, input entities | Gap | depend on gaps listed elsewhere |

## 7. System

| L11 feature | Status | Notes |
|---|---|---|
| About (model, firmware, DLP version, app version) | Done | |
| Save and restore projector picture settings | Done | new: profile stored in the app's own preferences |
| Updates and settings backup | Done | `modules/update` (separate PR) is compiled in when present |
| Wi-Fi, Bluetooth, date and time, language, apps | Delegated | Android settings screens |
| Original JMGO settings | Delegated | launches the stock app |
| Projection: keystone, focus, zoom, gimbal (PTZ), AI location | Delegated / Gap, copyrighted | needs the vendor camera and motor UI; reachable through "Original JMGO settings" |
| General: ambient light, screen protection, power behaviour | Delegated | stock app |
| Advanced: fan speed, high altitude | Excluded | fan and thermal writes are forbidden |
| Region Guard | Gap, copyrighted | community-mod code; not touched by rule |
| Diagnostics upload (`SettingsPlusDiagnostics`) | Excluded | sends data to a raw IP; not reproduced |

## 8. Community-mod extras present in L11

All of these come from the community "Settings+ v1.19" code. They are listed as gaps because the
only working implementation is that code; each one can be rewritten later as its own module.

| Feature | Status | Notes |
|---|---|---|
| Air mouse | Gap, copyrighted | |
| Quick actions panel | Gap, copyrighted | |
| Screensaver, video dimmer | Gap, copyrighted | |
| Laser idle timer | Excluded | laser control is forbidden |
| Phone transfer | Gap, copyrighted | |
| Dashboard, temperature monitor | Excluded | thermal readings |
| Wireless ADB toggle | Delegated | Android developer options |
| Weather widget | Gap, copyrighted | |

## Summary

* Every L11 picture, light, iris, gaming, 3D, sound and automation setting that maps to a known
  firmware key is reimplemented.
* What remains is either vendor UI that the original app still provides (projection, general),
  community-mod code, or a key whose protocol is not proven yet.
* Nothing is written to fan, thermal, laser, protection or iris-motor logic.
