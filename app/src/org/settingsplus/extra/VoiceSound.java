package org.settingsplus.extra;

import android.content.Context;
import org.settingsplus.core.Item;
import org.settingsplus.core.Page;
import org.settingsplus.hw.Middleware;

/**
 * "Dialogue & AI sound": firmware audio options the original app does not show (Dolby MS12, MediaTek
 * dialogue enhancer and AI vocal separation). All off by default; each keeps the firmware's own values
 * and gives them back when turned off.
 */
public final class VoiceSound {
    private VoiceSound() { }

    static final String SPEAKERS_ONLY = "The sound goes to an external device: this option works on the projector's speakers only.";

    /** True if any option here needs to be re-applied after a reboot or an output change. */
    public static boolean anyEnabled(Context c) {
        return DolbyAudio.nightWanted(c) || DolbyAudio.dialogueWanted(c) || AiSound.vocalOn(c) || AiSound.nightOn(c);
    }

    /** Re-applies the saved options on a worker thread (boot, output change). */
    public static void reapply(Context c) {
        final Context app = c.getApplicationContext();
        if (!anyEnabled(app) && !app.getSharedPreferences(DolbyAudio.PREFS, Context.MODE_PRIVATE).contains(DolbyAudio.KEY_BASELINE)
            && !app.getSharedPreferences(AiSound.PREFS, Context.MODE_PRIVATE).contains(AiSound.KEY_ORIG)) return;
        new Thread(new Runnable() { public void run() {
            DolbyAudio.apply(app);
            AiSound.apply(app);
        } }, "voice-sound").start();
    }

    static Item.Guard speakers() {
        return new Item.Guard() {
            public String check(Context c, int v) { return v != 0 && !SharedDsp.internalRoute(c) ? SPEAKERS_ONLY : null; }
        };
    }

    static Item.Guard aivs() {
        return new Item.Guard() {
            public String check(Context c, int v) { return v != 0 && !AiSound.available() ? "AI vocal separation is not available on this firmware." : null; }
        };
    }

    public static Page page() {
        Page p = new Page("voice_sound", "Dialogue & AI sound");
        p.intro("Firmware sound options for clearer voices and quieter nights. Each one gives the firmware's own setting back when turned off.");

        Item de = new Item("dialogue_enhancer", Item.Type.CHOICE, "Dialogue enhancer");
        de.values = new int[] {0, 1, 2, 3};
        de.labels = new String[] {"Off", "Low", "Medium", "High"};
        de.summary("The audio chip's own voice enhancer");
        de.backend = new Item.Backend() {
            public int read(Context c) { int v = DialogueEnhancer.read(); return v < 0 ? Middleware.UNAVAILABLE : v; }
            public boolean write(Context c, int v) { return DialogueEnhancer.write(v); }
        };
        de.guard = speakers();
        de.refused("The audio chip did not accept this level.");
        p.add(de);

        Item dd = new Item("dolby_dialogue", Item.Type.TOGGLE, "Dolby dialogue enhancement");
        dd.backend = new Item.Backend() {
            public int read(Context c) { return DolbyAudio.dialogueWanted(c) ? 1 : 0; }
            public boolean write(Context c, int v) { return DolbyAudio.writeDialogue(c, v != 0); }
        };
        dd.guard = speakers();
        dd.refused("The Dolby service refused the change.");
        p.add(dd);

        Item dn = new Item("dolby_night", Item.Type.TOGGLE, "Dolby night mode");
        dn.summary("Dolby dynamic range control at full strength: quieter explosions, louder whispers");
        dn.backend = new Item.Backend() {
            public int read(Context c) { return DolbyAudio.nightWanted(c) ? 1 : 0; }
            public boolean write(Context c, int v) {
                boolean ok = DolbyAudio.writeNight(c, v != 0);
                org.settingsplus.feature.BackgroundService.sync(c);
                return ok;
            }
        };
        dn.guard = speakers();
        dn.refused("The Dolby service refused the change.");
        p.add(dn);

        Item an = new Item("ai_night", Item.Type.TOGGLE, "AI night mode");
        an.summary("Voices at full level, music and effects at 35 %, with automatic volume control");
        an.backend = new Item.Backend() {
            public int read(Context c) { return AiSound.nightOn(c) ? 1 : 0; }
            public boolean write(Context c, int v) {
                boolean ok = AiSound.set(c, AiSound.KEY_NIGHT, v != 0);
                org.settingsplus.feature.BackgroundService.sync(c);
                return ok;
            }
        };
        an.guard = aivs();
        an.refused("The firmware did not accept every value.");
        p.add(an);

        Item av = new Item("ai_vocal", Item.Type.TOGGLE, "AI vocal separation");
        av.summary("Separate levels for voices and for music and effects (AI night mode takes priority)");
        av.backend = new Item.Backend() {
            public int read(Context c) { return AiSound.vocalOn(c) ? 1 : 0; }
            public boolean write(Context c, int v) {
                boolean ok = AiSound.set(c, AiSound.KEY_VOCAL, v != 0);
                org.settingsplus.feature.BackgroundService.sync(c);
                return ok;
            }
        };
        av.guard = aivs();
        av.refused("The firmware did not accept every value.");
        p.add(av);
        p.add(level("ai_voice_level", "Voice level", AiSound.KEY_VOICE));
        p.add(level("ai_music_level", "Music and effects level", AiSound.KEY_MUSIC));
        return p;
    }

    static Item level(String id, String title, final String key) {
        Item i = new Item(id, Item.Type.SLIDER, title);
        i.min = 0; i.max = 100; i.step = 5; i.unit = " %";
        i.backend = new Item.Backend() {
            public int read(Context c) { return AiSound.prefs(c).getInt(key, 100); }
            public boolean write(Context c, int v) { return AiSound.level(c, key, v); }
        };
        return i;
    }
}
