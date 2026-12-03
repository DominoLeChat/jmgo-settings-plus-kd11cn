package org.settingsplus.core;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.List;
import org.settingsplus.feature.AutoRestore;
import org.settingsplus.feature.BackgroundService;
import org.settingsplus.feature.GamingMode;
import org.settingsplus.feature.ProjectorProfile;
import org.settingsplus.hw.Device;
import org.settingsplus.hw.Keys;
import org.settingsplus.hw.Middleware;
import org.settingsplus.hw.Projector;
import org.settingsplus.mqtt.MqttPages;

/**
 * Every page and setting of the app. This is the single place to add a feature:
 * create an {@link Item} with a backend, add it to a page, done.
 */
public final class Catalog {
    private Catalog() { }

    private static List<Page> root;

    /** Top-level categories, in menu order. */
    public static synchronized List<Page> root() {
        if (root == null) root = build();
        return root;
    }

    /** All items reachable from the menu (depth-first, menu order). */
    public static List<Item> allItems() {
        List<Item> out = new ArrayList<>();
        for (Page p : root()) collect(p, out, new ArrayList<Page>());
        return out;
    }

    private static void collect(Page p, List<Item> out, List<Page> seen) {
        if (seen.contains(p)) return;
        seen.add(p);
        for (Item i : p.items) { out.add(i); if (i.link != null) collect(i.link, out, seen); }
    }

    // ------------------------------------------------------------------ builders

    static Item toggle(String id, String title, Item.Backend b) {
        Item i = new Item(id, Item.Type.TOGGLE, title); i.backend = b; i.hardware = true; return i;
    }

    static Item choice(String id, String title, Item.Backend b, int[] values, String... labels) {
        Item i = new Item(id, Item.Type.CHOICE, title); i.backend = b; i.values = values; i.labels = labels; i.hardware = true; return i;
    }

    static Item slider(String id, String title, Item.Backend b, int min, int max) {
        Item i = new Item(id, Item.Type.SLIDER, title); i.backend = b; i.min = min; i.max = max; i.hardware = true; return i;
    }

    public static Item action(String id, String title, Item.Action a) {
        Item i = new Item(id, Item.Type.ACTION, title); i.action = a; return i;
    }

    public static Item info(String id, String title, Item.Info f) {
        Item i = new Item(id, Item.Type.INFO, title); i.info = f; return i;
    }

    public static Item link(String id, Page p) {
        Item i = new Item(id, Item.Type.LINK, p.title); i.link = p; return i;
    }

    public static Item option(String id, String title, String prefKey, int def) {
        Item i = new Item(id, Item.Type.TOGGLE, title); i.backend = Backends.pref(prefKey, def); return i;
    }

    private static final int[] OFF_LOW_MID_HIGH = {0, 1, 2, 3};
    private static final String[] OFF_LOW_MID_HIGH_L = {"Off", "Low", "Medium", "High"};

    private static Item levels(String id, String title, Item.Backend b) {
        return choice(id, title, b, OFF_LOW_MID_HIGH, OFF_LOW_MID_HIGH_L);
    }

    // ------------------------------------------------------------------ pages

    private static List<Page> build() {
        List<Page> pages = new ArrayList<>();
        pages.add(picture());
        pages.add(light());
        pages.add(gaming());
        pages.add(threeD());
        pages.add(sound());
        pages.add(automation());
        pages.add(system());
        return pages;
    }

    private static Page picture() {
        Page p = new Page("picture", "Picture");
        p.add(choice("picture_mode", "Picture mode", Backends.tv(Keys.SET_PICTURE_MODE, Keys.GET_PICTURE_MODE, 0) /* see read override */,
            new int[]{Keys.PM_STANDARD, Keys.PM_VIVID, Keys.PM_MOVIE, Keys.PM_CINEMA, Keys.PM_SOFT, Keys.PM_GAME, Keys.PM_OFFICE,
                Keys.PM_DYNAMIC, Keys.PM_NATURAL, Keys.PM_SPORTS, Keys.PM_PC, Keys.PM_AUTO, Keys.PM_USER, Keys.PM_USER1},
            "Standard", "Vivid", "Movie", "Cinema", "Soft", "Game", "Office", "Dynamic", "Natural", "Sports", "Computer",
            "Automatic", "User", "User 1")
            .profile().refused("This picture mode is not available right now.")).backend = pictureModeBackend();
        p.add(link("picture_brightness", brightness()));
        p.add(link("picture_color", color()));
        p.add(link("picture_clarity", clarity()));
        p.add(toggle("ai_picture_engine", "AI picture engine", Backends.tv(Keys.AI_PICTURE_ENGINE, Keys.AI_PICTURE_ENGINE))
            .summary("AI optimisation for different video types").profile());
        p.add(toggle("anti_rainbow", "Rainbow moiré suppression", Backends.dlp(Keys.DLP_ANTI_RAINBOW))
            .summary("Unavailable when high refresh rate or VRR is on").profile());
        p.add(toggle("imax", "IMAX mode", Backends.dlp(Keys.DLP_IMAX))
            .summary("The firmware's IMAX picture mode").refused("The projector refused IMAX mode right now."));
        return p;
    }

    /** Picture mode is written with argument 0 and read with -1. */
    private static Item.Backend pictureModeBackend() {
        return new Item.Backend() {
            public int read(Context c) { return Projector.pictureMode(); }
            public boolean write(Context c, int v) { return Middleware.get().tvSet(Keys.SET_PICTURE_MODE, v, 0); }
        };
    }

    private static Page brightness() {
        Page p = new Page("brightness", "Brightness & contrast");
        p.add(slider("black_level", "Brightness (black level)", Backends.pic(Keys.SET_BRIGHTNESS, Keys.GET_BRIGHTNESS), 0, 100).profile());
        p.add(slider("contrast", "Contrast", Backends.pic(Keys.SET_CONTRAST, Keys.GET_CONTRAST), 0, 100).profile());
        p.add(slider("shadow_detail", "Shadow detail", Backends.tv(Keys.DARK_DETAIL, Keys.DARK_DETAIL), 0, 20)
            .summary("Brightens dark areas while preserving shadow detail").profile());
        p.add(choice("gamma", "Gamma", Backends.tv(Keys.SET_GAMMA, Keys.GET_GAMMA), new int[]{1, 2, 3}, "Low", "Medium", "High").profile());
        p.add(levels("dynamic_contrast", "Dynamic contrast", Backends.tv(Keys.SET_DYNAMIC_CONTRAST, Keys.GET_DYNAMIC_CONTRAST)).profile());
        p.add(levels("local_contrast", "Local contrast", Backends.tv(Keys.LOCAL_CONTRAST, Keys.LOCAL_CONTRAST)).profile());
        p.add(levels("ai_zone_contrast", "AI zone contrast", Backends.tv(Keys.AI_ZONE_CONTRAST, Keys.AI_ZONE_CONTRAST)).profile());
        p.add(choice("hdr_tone_mapping", "HDR tone mapping", Backends.tv(Keys.HDR_TONE_MAPPING, Keys.HDR_TONE_MAPPING),
            new int[]{3, 1, 2}, "Off", "Medium", "High").summary("Applies to HDR sources").profile());
        final String needDynamic = "Set HDR tone mapping to High (dynamic mapping) first.";
        Item.Guard dynamic = new Item.Guard() {
            public String check(Context c, int v) {
                return Middleware.get().tvGet(Keys.HDR_TONE_MAPPING) == 2 ? null : needDynamic;
            }
        };
        Item hs = slider("hdr_screen_size", "HDR screen size", Backends.screenPair(Keys.HDR_SCREEN_PARAM, 0), 60, 300)
            .unit(" in").summary("Used by HDR dynamic mapping").guard(dynamic).profile();
        hs.step = 10;
        p.add(hs);
        p.add(slider("hdr_screen_gain", "HDR screen gain", Backends.screenPair(Keys.HDR_SCREEN_PARAM, 1), 5, 20)
            .scale(10, 1).summary("Used by HDR dynamic mapping").guard(dynamic).profile());
        Item ds = slider("dv_screen_size", "Dolby Vision screen size", Backends.screenPair(Keys.DV_SCREEN_PARAM, 0), 60, 300)
            .unit(" in").summary("Used when playing Dolby Vision").profile();
        ds.step = 10;
        p.add(ds);
        p.add(slider("dv_screen_gain", "Dolby Vision screen gain", Backends.screenPair(Keys.DV_SCREEN_PARAM, 1), 5, 20)
            .scale(10, 1).summary("Used when playing Dolby Vision").profile());
        p.add(info("hdr_status", "HDR signal", new Item.Info() {
            public String text(Context c) {
                int v = Middleware.get().tvGet(Keys.GET_HDR_STATUS, 1);
                return v == Middleware.UNAVAILABLE ? "Unknown" : v > 0 ? "HDR detected" : "No HDR";
            }
        }));
        return p;
    }

    private static Page color() {
        Page p = new Page("color", "Colour");
        p.add(choice("color_temp", "Colour temperature", Backends.pic(Keys.SET_COLOR_TEMP, Keys.GET_COLOR_TEMP),
            new int[]{2, 1, 3, 0}, "Standard", "Warm", "Cool", "Custom").profile());
        Item cct = slider("cct", "Colour temperature (kelvin)", manualColorTemp(Keys.CCT), 4000, 19000).unit(" K").profile();
        cct.step = 100;
        cct.summary("Switches automatic colour temperature off first");
        p.add(cct);
        Item duv = slider("duv", "Tint (Duv)", new Item.Backend() {
            public int read(Context c) { return Backends.parseDuv(Middleware.get().tvGetString(Keys.DUV)); }
            public boolean write(Context c, int v) {
                Middleware mw = Middleware.get();
                if (mw.tvGet(Keys.GET_COLOR_TEMP_AUTO) == 1) mw.tvSet(Keys.SET_COLOR_TEMP_AUTO, 0, -1);
                return mw.tvSetString(Keys.DUV, Backends.formatDuv(v)) >= 0;
            }
        }, -32, 32).scale(1000, 3).summary("Green (-) to magenta (+) at the chosen colour temperature").profile();
        duv.step = 2;
        p.add(duv);
        p.add(slider("saturation", "Saturation", Backends.pic(Keys.SET_SATURATION, Keys.GET_SATURATION), 0, 100).profile());
        p.add(slider("hue", "Hue", Backends.pic(Keys.SET_HUE, Keys.GET_HUE), 0, 100).profile());
        p.add(choice("color_gamut", "Colour gamut", Backends.tv(Keys.SET_COLOR_SPACE, Keys.GET_COLOR_SPACE),
            new int[]{7, 3, 6, 1}, "Low", "Medium", "High", "Full range").profile());
        p.add(link("color_tuner", colorTuner()));
        return p;
    }

    /** CCT is ignored while automatic colour temperature is on: switch it off before writing (as the stock app does). */
    private static Item.Backend manualColorTemp(final int key) {
        return new Item.Backend() {
            public int read(Context c) { return Middleware.get().tvGet(key, 0); }
            public boolean write(Context c, int v) {
                Middleware mw = Middleware.get();
                if (mw.tvGet(Keys.GET_COLOR_TEMP_AUTO) == 1) mw.tvSet(Keys.SET_COLOR_TEMP_AUTO, 0, -1);
                return mw.tvSet(key, v, 0);
            }
        };
    }

    private static Page colorTuner() {
        Page p = new Page("color_tuner", "Colour tuner").intro("Hue and saturation of each colour, for the current picture mode.");
        String[] names = {"Red", "Green", "Blue", "Cyan", "Magenta", "Yellow", "Skin tone"};
        for (int i = 0; i < names.length; i++) {
            p.add(slider("hue_" + i, names[i] + " hue", Backends.tv(Keys.HUE_RED + i, Keys.HUE_RED + i), 0, 100).profile());
            p.add(slider("sat_" + i, names[i] + " saturation", Backends.tv(Keys.SAT_RED + i, Keys.SAT_RED + i), 0, 100).profile());
        }
        return p;
    }

    private static Page clarity() {
        Page p = new Page("clarity", "Clarity & motion");
        p.add(slider("sharpness", "Sharpness", Backends.pic(Keys.SET_SHARPNESS, Keys.GET_SHARPNESS), 0, 20).profile());
        p.add(levels("noise_reduction", "Noise reduction", Backends.pic(Keys.SET_NOISE_REDUCTION, Keys.GET_NOISE_REDUCTION)).profile());
        p.add(levels("mpeg_noise_reduction", "MPEG noise reduction", Backends.tv(Keys.SET_NOISE_REDUCTION, Keys.GET_NOISE_REDUCTION, 1)).profile());
        p.add(levels("smooth_gradation", "Smooth gradation", Backends.tv(Keys.DE_CONTOUR, Keys.DE_CONTOUR))
            .summary("Reduces banding in colour gradients").profile());
        p.add(levels("memc", "Motion smoothing (MEMC)", Backends.pic(Keys.SET_MEMC, Keys.GET_MEMC)).profile());
        p.add(toggle("extreme_memc", "Extreme speed MEMC", Backends.dlp(Keys.DLP_EXTREME_MEMC))
            .summary("Motion smoothing at high refresh rate").profile());
        p.add(toggle("aisr", "AI super resolution", Backends.tv(Keys.SET_AISR, Keys.GET_AISR)).profile());
        return p;
    }

    private static Page light() {
        Page p = new Page("light", "Light & iris").intro("Laser power and thermal settings are never changed by this app.");
        p.add(toggle("ai_dbl", "AI Dynamic Black 2.0", Backends.dlp(Keys.DLP_AI_DBL))
            .guard(new Item.Guard() {
                public String check(Context c, int v) { return v == 1 ? Projector.aiDblBlocker() : null; }
            })
            .after(new Item.After() {
                public void run(Context c, int v) { AutoRestore.get(c).userSet(v); }
            })
            .status(new Item.Info() {
                public String text(Context c) {
                    return AutoRestore.get(c).isPaused() ? "Paused by the firmware (VRR, high refresh rate or low latency). AutoRestore will switch it back on."
                        : "Deeper blacks in dark scenes";
                }
            }).profile());
        p.add(slider("brightness_level", "Brightness", new Item.Backend() {
            public int read(Context c) { return org.settingsplus.extra.Light.brightnessLevel() < 0 ? Middleware.UNAVAILABLE : org.settingsplus.extra.Light.brightnessLevel(); }
            public boolean write(Context c, int v) { return org.settingsplus.extra.Light.setBrightnessLevel(v); }
        }, 1, 10).summary("Light output, as in the original settings (sets the brightness preset to manual)").profile());
        p.add(org.settingsplus.extra.VideoDimmer.item());
        p.add(toggle("dynamic_iris", "Dynamic iris", Backends.dlp(Keys.DLP_DYNAMIC_IRIS))
            .guard(new Item.Guard() {
                public String check(Context c, int v) {
                    return v == 1 && Projector.contrastAuto() == 1
                        ? "Dynamic iris cannot be turned on while Contrast Auto is on. Turn Contrast Auto off first." : null;
                }
            }).summary("The iris follows the picture to improve contrast").profile());
        Item gear = slider("iris_position", "Iris position", Backends.dlp(Keys.DLP_APERTURE_GEAR), 0, 5).profile();
        gear.summary("Fixed aperture used when the dynamic iris is off");
        gear.range = new Item.Range() {
            public int max(Context c) {
                int n = Middleware.get().dlpGet(Keys.DLP_APERTURE_GEARS);
                return n > 0 && n <= 32 ? n - 1 : 5;
            }
        };
        p.add(gear);
        p.add(toggle("contrast_auto", "Contrast Auto", Backends.dlp(Keys.DLP_CONTRAST_AUTO))
            .guard(new Item.Guard() {
                public String check(Context c, int v) {
                    return v == 1 && Projector.iris() == 1
                        ? "Contrast Auto cannot be turned on while the dynamic iris is on. Turn the dynamic iris off first." : null;
                }
            }).profile());
        p.add(link("temperature", org.settingsplus.extra.Temperature.page()));
        return p;
    }

    private static Page gaming() {
        Page p = new Page("gaming", "Gaming & HDMI");
        Item gm = new Item("gaming_mode", Item.Type.TOGGLE, "Gaming mode");
        gm.hardware = true;
        gm.noVerify();
        gm.summary("VRR, high refresh rate, ALLM and ultra low latency in one switch");
        gm.backend = new Item.Backend() {
            public int read(Context c) { return GamingMode.isOn() ? 1 : 0; }
            public boolean write(Context c, int v) { return GamingMode.request(c, v == 1); }
        };
        p.add(gm);
        Item.Guard notWhileGaming = new Item.Guard() {
            public String check(Context c, int v) { return GamingMode.isBusy() ? "Gaming mode is still switching, try again in a few seconds." : null; }
        };
        p.add(toggle("vrr", "VRR", new Item.Backend() {
            public int read(Context c) { return Projector.vrr(); }
            public boolean write(Context c, int v) { Projector.setVrr(v == 1); return true; }
        }).guard(notWhileGaming));
        p.add(toggle("allm", "ALLM (auto low latency mode)", new Item.Backend() {
            public int read(Context c) { return Projector.allm(); }
            public boolean write(Context c, int v) { Projector.setAllm(v == 1); return true; }
        }).guard(notWhileGaming));
        p.add(toggle("high_refresh", "High refresh rate", Backends.tv(Keys.SET_HIGH_REFRESH, Keys.GET_HIGH_REFRESH))
            .guard(new Item.Guard() {
                public String check(Context c, int v) {
                    if (GamingMode.isBusy()) return "Gaming mode is still switching, try again in a few seconds.";
                    return v == 0 && Projector.vrr() == 1 ? "Turn VRR off first: the projector keeps high refresh rate on while VRR is on." : null;
                }
            }));
        p.add(choice("low_latency", "HDMI low latency", Backends.tv(Keys.AUTO_LOW_LATENCY_MODE, Keys.AUTO_LOW_LATENCY_MODE),
            new int[]{0, 1, 2}, "Off", "Game devices only", "All HDMI sources").guard(notWhileGaming)
            .summary("Turning low latency on disables motion smoothing"));
        p.add(choice("low_latency_level", "Low latency level", Backends.tv(Keys.AUTO_LOW_LATENCY_LEVEL, Keys.AUTO_LOW_LATENCY_LEVEL),
            new int[]{1, 2}, "Normal", "Ultra").guard(notWhileGaming));
        p.add(toggle("stream_low_latency", "Streaming low latency", Backends.tv(Keys.STREAM_LOW_LATENCY, Keys.STREAM_LOW_LATENCY)));
        p.add(toggle("hdmi_cec", "HDMI CEC", Backends.tv(Keys.SET_HDMI_CEC, Keys.GET_HDMI_CEC)));
        p.add(toggle("hdmi_arc", "HDMI ARC", Backends.tv(Keys.SET_HDMI_ARC, Keys.GET_HDMI_ARC)));
        p.add(choice("hdmi_color_range", "HDMI colour range", Backends.tv(Keys.SET_COLOR_RANGE, Keys.GET_COLOR_RANGE),
            new int[]{2, 0, 1}, "Auto", "Full (0-255)", "Limited (16-235)").profile());
        p.add(info("input_signal", "Input signal", new Item.Info() {
            public String text(Context c) {
                Middleware mw = Middleware.get();
                if (!mw.isSignalLocked()) return "No signal";
                String res = mw.getInputResolution();
                int fps = mw.getInputFrameRate();
                return (res == null ? "?" : res.trim()) + (fps > 0 && fps != Middleware.UNAVAILABLE ? " · " + fps + " Hz" : "");
            }
        }));
        return p;
    }

    private static Page threeD() {
        Page p = new Page("3d", "3D").intro("Play a 3D source, then choose its format. Frame packing is the Blu-ray 3D format.");
        p.add(choice("3d_mode", "3D mode", Backends.tv(Keys.SET_3D_MODE, Keys.GET_3D_MODE, 1) /* see 3D backend */,
            new int[]{0, 1, 2, 3}, "Off", "Side by side", "Top and bottom", "Frame packing (Blu-ray 3D)")
            .refused("The projector did not accept this 3D format. A compatible 3D source may be required.")).backend = threeDBackend();
        p.add(toggle("3d_swap", "Swap left and right", Backends.tv(Keys.SET_3D_LR_SWAP, Keys.GET_3D_LR_SWAP))
            .summary("Use it if the 3D picture looks wrong"));
        p.add(info("3d_source", "Blu-ray 3D source", new Item.Info() {
            public String text(Context c) {
                int v = Middleware.get().tvGet(Keys.GET_FRAME_PACKING_SOURCE);
                return v == Middleware.UNAVAILABLE ? "Unknown" : v == 1 ? "Frame packing signal detected" : "Not detected";
            }
        }));
        return p;
    }

    /** 3D mode: written with argument 1, read with -1 (as the stock app does). */
    private static Item.Backend threeDBackend() {
        return new Item.Backend() {
            public int read(Context c) { return Middleware.get().tvGet(Keys.GET_3D_MODE); }
            public boolean write(Context c, int v) { return Middleware.get().tvSet(Keys.SET_3D_MODE, v, 1); }
        };
    }

    private static Page sound() {
        Page p = new Page("sound", "Sound");
        p.add(choice("sound_mode", "Sound mode", Backends.tv(Keys.SET_SOUND_MODE, Keys.GET_SOUND_MODE),
            new int[]{0, 1, 2, 3, 4}, "Standard", "Music", "Movie", "News", "User").profile());
        p.add(toggle("surround", "Surround", Backends.tv(Keys.SET_SURROUND, Keys.GET_SURROUND)).profile());
        p.add(slider("bass", "Bass", Backends.tv(Keys.SET_BASS, Keys.GET_BASS), 0, 100).profile());
        p.add(slider("treble", "Treble", Backends.tv(Keys.SET_TREBLE, Keys.GET_TREBLE), 0, 100).profile());
        p.add(slider("balance", "Balance", Backends.tv(Keys.SET_BALANCE, Keys.GET_BALANCE), 0, 100).profile());
        p.add(org.settingsplus.extra.FineVolume.item());
        p.add(link("equalizer", org.settingsplus.extra.Equalizer.page()));
        p.add(link("night_sound", org.settingsplus.extra.NightSound.page()));
        p.add(link("voice_sound", org.settingsplus.extra.VoiceSound.page()));
        p.add(action("android_sound", "Android sound settings", openIntent(new Intent(Settings.ACTION_SOUND_SETTINGS))));
        return p;
    }

    private static Page automation() {
        Page p = new Page("automation", "Automation");
        Item ar = option("autorestore", "AutoRestore AI Dynamic Black", "autorestore_enabled", 1);
        ar.summary("Turns AI Dynamic Black back on after the firmware switched it off for VRR, high refresh rate or low latency");
        ar.after = new Item.After() { public void run(Context c, int v) { BackgroundService.sync(c); } };
        p.add(ar);
        p.add(info("autorestore_state", "AutoRestore state", new Item.Info() {
            public String text(Context c) {
                if (!AutoRestore.enabled(c)) return "Disabled";
                AutoRestore a = AutoRestore.get(c);
                String w = a.wanted() == 1 ? "AI DBL wanted on" : a.wanted() == 0 ? "AI DBL wanted off" : "learning your choice";
                return w + (a.isPaused() ? " · waiting to restore" : "");
            }
        }));
        p.add(org.settingsplus.key.KeyServiceControl.item());
        p.add(link("mqtt", MqttPages.main()));
        return p;
    }

    private static Page system() {
        Page p = new Page("system", "System");
        p.add(link("about", about()));
        Item op = new Item("panel_opacity", Item.Type.SLIDER, "Panel opacity");
        op.backend = Backends.pref("panel_opacity", 100); op.min = 40; op.max = 100; op.step = 5; op.unit = " %";
        op.summary("How much of the picture shows through the Settings+ panel; applies the next time it opens");
        p.add(op);
        p.add(action("dashboard", "Dashboard", new Item.Action() {
            public String run(Context c) { org.settingsplus.extra.Dashboard.open(c); return null; }
        }).summary("Tiles for quick actions, apps and live values; long-press OK or Menu to change a tile"));
        p.add(action("profile_save", "Save projector settings", new Item.Action() {
            public String run(Context c) { return ProjectorProfile.save(c); }
        }).summary("Stores picture, light and sound values in the app (included in backups)"));
        p.add(action("profile_restore", "Restore projector settings", new Item.Action() {
            public String run(Context c) { return ProjectorProfile.restore(c); }
        }).confirm("Write the saved picture, light and sound values back to the projector?")
            .status(new Item.Info() { public String text(Context c) { return ProjectorProfile.describe(c); } }));
        p.add(action("updates", "Updates & backup", new Item.Action() {
            public String run(Context c) {
                Intent i = new Intent().setComponent(new ComponentName(c, "com.jmgo.setting.update.UpdateActivity"));
                return start(c, i, "The update module is not included in this build.");
            }
        }));
        p.add(link("remote_keys", org.settingsplus.extra.RemoteKeys.page()));
        p.add(link("air_mouse", org.settingsplus.mouse.AirMouseSettings.page()));
        p.add(action("phone_transfer", "Send from phone", new Item.Action() {
            public String run(Context c) { org.settingsplus.transfer.PhoneTransfer.open(c); return null; }
        }).summary("Scan a QR code with your phone to send files or text to the projector over Wi-Fi"));
        p.add(action("recent_apps", "Recent apps", new Item.Action() {
            public String run(Context c) { org.settingsplus.extra.RecentApps.open(c); return null; }
        }));
        p.add(link("weather", org.settingsplus.extra.Weather.page()));
        p.add(link("screensaver", org.settingsplus.extra.Screensaver.page()));
        p.add(link("wireless_adb", org.settingsplus.extra.WirelessAdb.page()));
        p.add(link("region_guard", org.settingsplus.region.RegionGuard.page()));
        p.add(link("system_tweaks", org.settingsplus.extra.SystemTweaks.page()));
        p.add(link("keyboard", org.settingsplus.ime.KeyboardSettings.page()));
        p.add(action("wifi", "Wi-Fi", openIntent(new Intent(Settings.ACTION_WIFI_SETTINGS))));
        p.add(action("bluetooth", "Bluetooth", openIntent(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))));
        p.add(action("datetime", "Date & time", openIntent(new Intent(Settings.ACTION_DATE_SETTINGS))));
        p.add(action("language", "Language", openIntent(new Intent(Settings.ACTION_LOCALE_SETTINGS))));
        p.add(action("apps", "Apps", openIntent(new Intent(Settings.ACTION_APPLICATION_SETTINGS))));
        p.add(action("android_settings", "All Android settings", openIntent(new Intent(Settings.ACTION_SETTINGS))));
        p.add(action("stock_settings", "Original JMGO settings", new Item.Action() {
            public String run(Context c) {
                return org.settingsplus.key.StockMenu.openOriginal(c) ? null : "The original settings app was not found.";
            }
        }).summary("Projection, keystone, focus and network pages (Chinese)"));
        return p;
    }

    private static Page about() {
        Page p = new Page("about", "About");
        p.add(info("model", "Model", new Item.Info() { public String text(Context c) { return Device.model(); } }));
        p.add(info("firmware", "Firmware", new Item.Info() { public String text(Context c) { return Device.firmware() + " (Android " + Build.VERSION.RELEASE + ")"; } }));
        p.add(info("dlp_version", "DLP firmware", new Item.Info() {
            public String text(Context c) { String s = Middleware.get().dlpGetString(Keys.DLP_FW_VERSION); return s == null || s.trim().length() == 0 ? "Unknown" : s.trim(); }
        }));
        p.add(info("app_version", "Settings+ version", new Item.Info() {
            public String text(Context c) {
                try { PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0); return pi.versionName + " (" + pi.versionCode + ")"; }
                catch (Exception e) { return "?"; }
            }
        }));
        p.add(info("service", "Projector service", new Item.Info() {
            public String text(Context c) {
                String r = Device.refusalReason();
                return r == null ? "Connected · changes enabled" : "Read-only: " + r;
            }
        }));
        p.add(info("licence", "Licence", new Item.Info() {
            public String text(Context c) { return "Apache-2.0 · not affiliated with JMGO · source and credits on GitHub"; }
        }));
        return p;
    }

    // ------------------------------------------------------------------ helpers

    static Item.Action openIntent(final Intent i) {
        return new Item.Action() { public String run(Context c) { return start(c, i, "This screen is not available on this projector."); } };
    }

    static String start(Context c, Intent i, String missing) {
        try {
            if (i.resolveActivity(c.getPackageManager()) == null) return missing;
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return null;
        } catch (Throwable t) { return missing != null ? missing : "Could not open: " + t.getMessage(); }
    }
}
