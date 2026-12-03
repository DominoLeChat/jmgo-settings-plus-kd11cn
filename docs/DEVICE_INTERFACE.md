# Projector service interface (KD11CN, firmware 1.1.52.6)

The open-source app (`app/`) does not ship any JMGO code. It talks to the projector through the system
service that the firmware itself publishes for apps. This page lists the interoperability facts the app
relies on, and how each was established.

Evidence: **F** read in the firmware image 1.1.52.6 · **A** observed in how the stock settings app (8.1.1158)
and Settings+ L11 call the service · **T** confirmed on the device by the maintainer (L-series tests) · *to test* otherwise.

## Service and access

| Fact | Value | Evidence |
|---|---|---|
| Android version | 14 (SDK 34), `userdebug`, MediaTek platform | F (`post-build` of the OTA) |
| Service name | `jmgomiddle-01` (`ServiceManager.getService`) | F (`vendor_service_contexts`), A |
| Who may look it up | `platform_app`, `system_app`, `system_server`, `untrusted_app_27`, `untrusted_app` | F (`vendor_sepolicy.cil`) |
| Consequence for apps | targetSdk 26–28 (`untrusted_app_27`) or ≥ 34 (`untrusted_app`). **targetSdk 29–33 cannot reach it.** The app targets 28, like L11 | F, T (L11) |
| Hidden API | `android.os.ServiceManager.getService` by reflection (allowed for targetSdk 28) | A, T (L11) |
| Client library on the device | `/system/framework/com.jmgo.middleware.jar` is on the boot classpath; the app does **not** use it, it sends the same Binder transactions itself | F |

## Interfaces (standard AIDL Binder layout: interface token, arguments, `readException`, result)

`com.jmgo.middleware.service.IJmGOSystemService` (the service itself) — transaction → returns a sub-service binder:
1 TV settings · 2 TV factory · 3 HDMI input · 4 private storage · 5 DLP · 6 hippo · 7 user events. The app uses 1, 3 and 5.

| Interface | Code | Call |
|---|---|---|
| `com.jmgo.middleware.tv.IJmGOTvSettingService` | 1 | `boolean set(int key, int value, int arg)` |
| | 2 | `int get(int key, int arg)` |
| | 3 / 4 | `int setString(int key, String)` / `String getString(int key)` |
| `com.jmgo.middleware.dlp.IJmGODlpManagerService` | 1 / 2 | `int set(int key, int value)` / `int get(int key)` |
| | 4 / 6 | `String getString(int key)` / `int[] getArray(int key)` |
| `com.jmgo.middleware.tv.IJmGOTvInputSrcService` | 1 | `String getIptsRslt()` (input resolution) |
| | 7 | `int getIptsFrameRate()` |
| | 0xb / 0xc | `int setAllmMode(int)` / `int getAllmMode()` |
| | 0xd / 0xe | `int setVrrMode(int)` / `int getVrrMode()` |
| | 0xf | `boolean isSignalLocked()` |

TV settings use one key to write and another to read. The `arg` is 0 for the basic picture levels and the
colour temperature, 1 for MPEG noise reduction and the HDR status, −1 for everything else (as the stock app does).

## Keys used by the app

All keys are in `app/src/org/settingsplus/hw/Keys.java`. Summary (write key / read key):

| Setting | TV keys | Values | Evidence |
|---|---|---|---|
| Picture mode | 0xe (arg 0) / 0x3f6 | firmware enum ordinal: 0 dynamic, 1 standard, 2 soft, 3 user, 4 game, 5 auto, 6 PC, 7 vivid, 8 natural, 9 sports, 10 user 1, 12 office, 13 cinema, 14 movie, 16–18 overlap modes (set by the firmware) | A |
| Brightness (black level) / contrast / hue / sharpness / saturation | 0x8 / 0x3f0, 0x9 / 0x3f1, 0xa / 0x3f2, 0xb / 0x3f3, 0xc / 0x3f4 (arg 0) | 0–100 (sharpness 0–20) | A |
| Colour temperature | 0xd / 0x3f5 (arg 0) | 0 custom, 1 warm, 2 standard, 3 cool | A |
| Colour temperature in kelvin | 0x584 (arg 0) | 4000–19000; automatic colour temperature (0x29 / 0x411) is switched off first | A |
| MEMC | 0xf / 0x3f7 (arg 0) | 0–3 | A, *to test* |
| Noise reduction / MPEG NR | 0x10 / 0x3f8 (arg 0 / arg 1) | 0 off … 3 high | A |
| Gamma | 0x30 / 0x418 | 1 low, 2 medium, 3 high | A |
| Dynamic contrast | 0x31 / 0x419 | 0 off … 3 high | A |
| Colour gamut | 0x41 / 0x429 | 7 low, 3 medium, 6 high, 1 full | A |
| Local contrast, AI zone contrast, smooth gradation | 0x501, 0x581, 0x504 | 0 off … 3 high | A |
| HDR tone mapping | 0x502 | 3 off, 1 medium, 2 high | A |
| Shadow detail | 0x580 | 0–20 | A |
| HDR screen size / gain (string) | 0x564 via setString/getString (transactions 3/4) | `"size:gain"`, size 60–300 inches step 10, gain ×10 5–20; only applied while HDR tone mapping = 2 | A, T (K5) |
| Dolby Vision screen size / gain (string) | 0x561 via setString/getString | same format and ranges | A, T (K5) |
| Tint, Duv (string) | 0x585 via setString/getString | decimal `"-0.032"` … `"0.032"`, step 0.002; automatic colour temperature switched off first | A, *to test* |
| HDMI colour range | 0x18 / 0x400 | 0 full (0–255), 1 limited (16–235), 2 auto | A, T (earlier line) |
| AI picture engine, AI super resolution | 0x507, 0x3b / 0x423 | 0/1 | A, *to test* |
| Per-colour hue / saturation | 0x521–0x527 / 0x511–0x517 | 0–100 (R G B C M Y skin) | A |
| High refresh rate | 0x40 / 0x428 | 0/1; cannot be turned off while VRR is on | A, T |
| HDMI low latency mode / level | 0x540, 0x541 | mode 0 off, 1 game devices, 2 all HDMI; level 1 normal, 2 ultra | A, T |
| Low latency active (read only) | 0x40f | 0/1 | A, T |
| 3D mode | 0x1 (arg 1) / 0x3e9 | 0 off, 1 side by side, 2 top-bottom, 3 auto = frame packing (the OEM service decides) | A, *to test* |
| 3D L/R swap | 0x5 / 0x3ed | 0/1 | A |
| HDMI CEC / ARC | 0x7 / 0x3ef, 0x22 / 0x40a | 0/1 | A |
| Sound mode, bass, treble, balance, surround | 0x1b / 0x403, 0x19 / 0x401, 0x1a / 0x402, 0x1c / 0x404, 0x20 / 0x408 | modes 0 standard … 4 user; levels 0–100 | A, *to test* |

| DLP setting | Key | Values | Evidence |
|---|---|---|---|
| AI Dynamic Black Level 2.0 | 0x380 | 0/1; refused by the stock UI while VRR / high refresh rate / office overlap | A, T |
| Dynamic iris | 0x214 | 0/1; exclusive with Contrast Auto | A, T (K5) |
| Iris position (fixed aperture) | 0x213 | 0 … (0x212 − 1) | A, *to test* |
| Contrast Auto | 0x3b1 | 0/1 | A, T |
| Extreme speed MEMC | 0x3b3 | 0/1 | A |
| Rainbow moiré suppression | 0x20a | 0/1 | A |
| DLP firmware / model strings | 0x7e / 0x7f | strings | A |

Read only, for the temperature page: DLP string 0x105 (JSON with `dmd_temperatures` and `laserN_temperatures`),
DLP 0x70 (fan duty), `/sys/class/thermal/thermal_zone0/temp` (processor), `/sys/class/jmgo_fan/tachometer`
(fan speeds, space-separated). Evidence: A, T (L11 temperature page); *to test with this app*.

Never written by the app (project rule): fan (0x70 and related), laser / light source power, thermal and
protection thresholds, iris motor calibration, factory interface.

## Other interfaces

| What | Interface | Use in Settings+ | Evidence |
|---|---|---|---|
| JMGO Bluetooth remote motion sensor | Bonded device named `JMGO Controller`; GATT service `0x3661`, notify `0x7264` (CCCD `0x2902`), command `0x656e`: write `6A 01` to start, `6A 00` to stop. Notifications of 16+ bytes with byte 2 = `0xAA` carry six little-endian int16 from byte 4: accelerometer x, y, z (16384 per g), gyroscope x, y, z (16.4 per °/s) | Air mouse | A, T (L11) |
| OEM system service | `com.jmgo.systemapi/.SettingService`, interface `com.jmgo.systemapi.ISettings`: 9 = `setInputMethod(String)`, 10 = `execCommand(String)` (no shell), 0x10 = `delFile(String)` → int, 0x11 = `copyFile(String from, String to)` → int, 0x1a = `getFileSize(String)` → long | Starts the air-mouse helper; `setprop` when the app may not set a property itself; installs/removes the Intent Firewall rule; keyboard choice fallback (`hw/SystemApi.java`) | A, T (L11 used the same calls); *to test with this app* |
| System properties | `jmgo.update.ota.enable` (0 = no OTA, not persistent: set again at boot), `persist.hippo.debug.bpm` (0 = keep background apps), `persist.bluetooth.disableabsvol` (false = volume sync), `vendor.mtk.aivs.debug.enable` / `.voice.percentage` / `.accomp.percentage` | System tweaks, AI vocal separation | A, T (L11) |
| Intent Firewall rule | `/data/system/ifw/settingsplus-regional-warning.xml` blocking `com.jmgo.mtc/com.jmgo.module_function.mvvm.v.activity.DialogActivity` | Hide the region warning | A, T (L11 used the same rule) |
| Dolby MS12 service | Package `com.dolby.android.audio.service`, action and descriptor `com.dolby.android.audio.service.IDolbyAudioService`. Get DRC (stereo mode/boost/cut, multichannel mode/boost/cut) `0x12 0x24 0x27 0x16 0x18 0x1b`, set `0x11 0x23 0x26 0x15 0x17 0x1a`, strength ranges `0x25 0x28 0x19 0x1c` (int array {min,max}), `0x4d` isSupported(feature), `0xb` set dialogue enhancement on all outputs (8 on, 0 off; reply 0 = OK) | Dolby dialogue enhancement, Dolby night mode (`extra/DolbyAudio.java`) | A, T (L11) |
| Automatic volume control | TV setting: write key `0x1f` (extra −1), read key `0x407` | AI night mode | A, T (L11) |
| MediaTek dialogue enhancer | `vendor.mediatek.api.mtktvapi-aidl-client.so`: `a_mtktvapi_config_get_value(0xffff, "g_audio__dialogue_enhancer", int*)`, `a_mtktvapi_config_set_value(0xffff, name, level 0-3, 3)`; loaded at run time by `app/native/audio_bridge.c` | Dialogue enhancer | A, T (L11) |
| IMAX mode | DLP key `0x183` (0/1) | Picture > IMAX mode | A, T (L11) |
| Region checks | DNS names under `sorstek.com`; HTTP GET `/microservice-tmu/tmu/regional/v1/check`, `/machine/channel_transregional_check`, `/machine/industry_transregional_check` on the JMGO gateway hosts and on a fixed server address, port 9999 (see `region/Rules.java`) | Region Guard answers them locally | A, T (L11) |
| Virtual mouse | `/dev/uinput`, opened by the helper (system uid), relative X/Y, wheel, left/right buttons | Air mouse system pointer | *to test* |

## How this was established

1. The 1.1.52.6 OTA (`payload.bin`) was unpacked (system, system_ext, vendor, product EROFS images).
2. SELinux: `vendor/etc/selinux/vendor_service_contexts` and `vendor_sepolicy.cil` (lines quoted above), and
   `system/etc/selinux/plat_seapp_contexts` for the targetSdk → domain mapping.
3. The transaction numbers and keys were read from how the stock settings app and L11 call the service
   (decoded privately; no vendor code or text is reproduced here — only numbers and their meaning).
