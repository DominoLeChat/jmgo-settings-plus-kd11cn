package com.jmgo.setting.update;

/**
 * Where updates come from. One place to change.
 *
 * Two channels, each described by a small file attached to the fixed GitHub release {@code channels}:
 * {@code <repo>/releases/download/channels/stable.properties} and {@code .../alpha.properties}.
 * The release workflow rewrites them; each points to the APK of a versioned release of the same repository.
 * While {@link #REPO} is empty the updater reports "not configured" and never touches the network.
 */
public final class UpdateConfig {
    private UpdateConfig() {}

    /**
     * "owner/name" of the public GitHub repository that publishes releases. Left empty in the source:
     * the release workflow fills it in from the repository it runs in, so forks update from themselves.
     */
    public static final String REPO = "";

    /** Prefix of the channel file names: "" for the stand-alone app, "l11-" for the patched original app (set by l11/build.sh). */
    public static final String CHANNEL_PREFIX = "";

    public static final String STABLE = "stable", ALPHA = "alpha";
    public static final String CHANNELS_TAG = "channels";

    /** Hard limits so a broken or hostile server cannot fill the disk. */
    public static final long MAX_MANIFEST_BYTES = 16 * 1024;
    public static final long MAX_APK_BYTES = 200L * 1024 * 1024;
    public static final int CONNECT_TIMEOUT_MS = 15000;
    public static final int READ_TIMEOUT_MS = 30000;

    /** Automatic check at most once per this interval (only if the user turned it on). */
    public static final long AUTO_CHECK_INTERVAL_MS = 24L * 3600 * 1000;

    /** Backups kept in the app's private storage (oldest deleted first). */
    public static final int KEEP_BACKUPS = 5;

    public static boolean configured() { return REPO.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"); }

    /** {@code https://github.com/<REPO>/releases/download/} */
    public static String downloadBase() { return "https://github.com/" + REPO + "/releases/download/"; }

    public static String channelUrl(String channel) {
        if (!STABLE.equals(channel) && !ALPHA.equals(channel)) throw new IllegalArgumentException("unknown channel");
        return downloadBase() + CHANNELS_TAG + "/" + CHANNEL_PREFIX + channel + ".properties";
    }
}
