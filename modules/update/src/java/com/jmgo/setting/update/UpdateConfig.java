package com.jmgo.setting.update;

/**
 * Where updates come from. One place to change.
 *
 * The updater reads {@code <RELEASES_BASE>/update.properties} from the newest GitHub release
 * (GitHub serves {@code /releases/latest/download/<asset>} as a stable redirect, no API key,
 * no rate limit). While {@link #REPO} is empty the updater reports "not configured" and never
 * touches the network.
 */
public final class UpdateConfig {
    private UpdateConfig() {}

    /** "owner/name" of the public GitHub repository that publishes releases. Set at release time. */
    public static final String REPO = "";

    /** Manifest asset attached to every release. */
    public static final String MANIFEST = "update.properties";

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

    public static String releasesBase() { return "https://github.com/" + REPO + "/releases/latest/download/"; }
}
