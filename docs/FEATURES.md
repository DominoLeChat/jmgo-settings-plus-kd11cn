# Features

Settings+ is a **companion** to the projector's own settings app. The original JMGO settings app
(`com.jmgo.setting.x`, version 8.1.1158 on firmware 1.1.52.6) is a system app: it stays installed and keeps
doing its job (projection, network, accounts...). Settings+ is installed next to it and adds:

* an English interface for the picture, light, gaming, 3D and sound settings;
* firmware features that the original app hides on the KD11CN, notably the **dynamic iris**;
* new tools: Gaming mode, AutoRestore, picture profiles, Home Assistant (MQTT), settings-key shortcut.

Settings+ contains no code, resources or text from the original app. It talks to the projector's
settings service directly; see [`DEVICE_INTERFACE.md`](DEVICE_INTERFACE.md).

Columns: **Original app** = what the original app offers on the KD11CN (*Yes*, *Hidden* = the firmware
supports it but the app does not show it, *No*). **Settings+** = *Yes* (compiled, to test on the projector),
*Opens original* (the row opens the original app or Android screen), *Not yet*, *Never* (project rule).

## Picture

| Feature | Original app | Settings+ |
|---|---|---|
| Picture mode, brightness, contrast, saturation, hue, sharpness | Yes | Yes |
| Gamma, dynamic/local/AI zone contrast, shadow detail | Yes | Yes |
| HDR tone mapping, HDR signal status | Yes | Yes |
| HDR screen size and gain (dynamic mapping) | Hidden | Yes |
| Dolby Vision screen size and gain | Hidden | Yes |
| Colour temperature presets and kelvin (4000-19000 K) | Yes | Yes |
| Tint (Duv) | Hidden | Yes |
| Colour gamut, colour tuner (hue/saturation per colour) | Yes | Yes |
| Noise reduction, MPEG NR, smooth gradation, AI super resolution | Yes | Yes |
| MEMC | Yes | Yes |
| MEMC extreme speed | Hidden | Yes |
| AI picture engine, anti-rainbow | Yes | Yes |
| 11-point white balance, RGB gains | Yes | Not yet (index protocol not proven) |
| Reset picture mode | Yes | Not yet |

## Light and iris

| Feature | Original app | Settings+ |
|---|---|---|
| **Dynamic iris** | Hidden | Yes |
| Iris position (fixed aperture) | Hidden | Yes |
| Contrast Auto | Yes | Yes (refused while the dynamic iris is on, and the other way round) |
| AI dynamic black level | Yes | Yes |
| Brightness (10 levels) | Yes | Yes |
| Video dimmer: darker than the lowest brightness, light source untouched | No | Yes, off by default |
| AutoRestore: turns AI DBL and the dynamic iris back on after the firmware switches them off (VRR, HFR, low latency) | No | Yes (on by default, can be turned off) |

## Gaming and HDMI

| Feature | Original app | Settings+ |
|---|---|---|
| VRR, ALLM, high frame rate, low latency (mode, level, streaming) | Yes | Yes |
| Gaming mode: one switch, safe ON/OFF order | No | Yes |
| HDMI colour range (auto, 0-255, 16-235) | Hidden | Yes |
| HDMI CEC, ARC, input signal info | Yes | Yes |
| EDID version | Yes | Opens original |

## 3D

| Feature | Original app | Settings+ |
|---|---|---|
| 3D side by side, top/bottom, left/right swap | Yes | Yes |
| Frame packing (Blu-ray 3D) | Hidden | Yes (the firmware decides; its refusal is shown) |

## Sound

| Feature | Original app | Settings+ |
|---|---|---|
| Sound mode, surround, bass, treble, balance | Yes | Yes |
| Output device | Yes | Opens Android sound settings |
| Fine volume: 100 steps instead of 25 (projector speakers) | No | Yes, off by default |
| 5-band equalizer with up to 24 named profiles | No | Yes, off by default |
| Night mode: 3-band compressor, limiter, optional clearer dialogue (projector speakers) | No | Yes, off by default |

## Automation and system

| Feature | Original app | Settings+ |
|---|---|---|
| Home Assistant / MQTT (picture, light, gaming, 3D, sound, current app) | No | Yes, off by default |
| Settings key opens Settings+ | No | Yes, off until enabled in Accessibility |
| Remote keys: short and long press of the settings, colour, cast and karaoke keys open an app or a quick action | Partly (one app per colour key) | Yes, off until enabled in Accessibility |
| Quick actions: gaming mode, MEMC level, next active input, brightness, smart brightness, iris steps, video dimmer, recent apps, air mouse, send from phone | No | Yes |
| Air mouse with the JMGO remote's motion sensor (calibration, speed; OK clicks, Back exits) | No | Yes, off until a key is given the action |
| Send from phone: QR code, files to Download/SettingsPlus, text to the clipboard (local Wi-Fi, 10-minute session) | No | Yes, only while its screen is open |
| Recent apps | No | Yes (needs the remote keys service) |
| Outdoor weather for a chosen city (Open-Meteo, MET Norway fallback) | No | Yes, off until a city is set |
| Dashboard: grid of tiles for quick actions, apps and live values (temperatures, fan, brightness, Wi-Fi, Bluetooth) | No | Yes |
| Save / restore picture and light settings | No | Yes |
| Updates and settings backup | No | Yes (`modules/update`) |
| About (model, firmware, light engine version) | Yes | Yes |
| Screensaver: on/off, choice, delay, sleep timer | Partly | Yes |
| Wireless ADB on a fixed port (5558) | No | Yes, off by default |
| Temperatures (read only): DMD, lasers, processor, fan; optional 24 h history and warning | Hidden (engineering menu) | Yes, history and warning off by default |
| Region Guard: local VPN that answers the region checks and blocks the JMGO cloud (sorstek.com) | No | Yes, off by default |
| Projection: keystone, focus, zoom, gimbal, AI positioning | Yes | Opens original |
| Wi-Fi, Bluetooth, date, language, apps, general, power | Yes | Opens original / Android |
| Fan, high altitude, laser, thermal protection | Yes | Never (left to the original app) |

## From earlier patched builds, not in Settings+ yet

The earlier Settings+ builds (up to L11) were patches of the original app. Their extra features below
only exist as code we cannot redistribute; each one needs a clean rewrite first.

| Feature | Status |
|---|---|
| Region Guard | Rewritten (local VPN; see Automation and system); to test on the projector |
| Air mouse | Rewritten (see Automation and system); to test on the projector |
| Phone transfer | Rewritten as "Send from phone"; to test on the projector |
| Night sound mode | Rewritten (compressor, limiter, clearer dialogue); to test on the projector |
| Dashboard | Rewritten: 24 tiles (quick actions, apps, live values), each tile can be changed; to test on the projector |
| Laser idle timer | Dropped (maintainer's choice) |
| Temperature monitor and alerts (read only) | Rewritten: live values, 24 h history summary, optional warning (no chart yet); to test on the projector |
| Diagnostics upload | Never (sent data to a fixed server) |

## Other L11 extras, not in Settings+ yet

These were also in L11 but have no clean rewrite yet. Each is a gap to close in a later version, or is
left out for the reason given.

| Feature in L11 | Status |
|---|---|
| Firmware update guard (blocks OTA updates through a system property) | Not yet |
| IMAX mode (DLP request) | Not yet |
| Dolby MS12 dialogue enhancement (Dolby audio service) | Not yet; Night mode's "Clearer dialogue" is an own equalizer instead |
| AI vocal / AI night sound (MediaTek AIVS) | Not yet |
| Bluetooth absolute volume on/off | Not yet |
| Keep background apps alive (process policy) | Not yet |
| Block the regional warning screen (intent firewall rule) | Not yet; Region Guard already answers the region checks |
| Wired USB debugging switch | Not yet; wireless ADB is in Settings+ |
| Automatic permission grants through the system service | Not yet; the install script grants the permissions |
| On-screen keyboard (input method) | Not yet |
| Light at zero and brightness below the lowest level | Not yet; needs review because it changes the light source (the video dimmer darkens the picture instead) |
| Menu panel transparency | Not applicable (it styled the original app's menus) |
| Time zone names | Opens Android settings |
| Protection settings page | Never (fan and thermal protection are left to the original app) |
