package org.settingsplus.hw;

/**
 * Setting keys of the projector service, firmware 1.1.52.6 (KD11CN).
 *
 * <p>TV settings use a different key to write ({@code SET_*}) and to read ({@code GET_*}). DLP keys are the
 * same for both. Values and meanings were established from the behaviour of the stock settings app and
 * from the maintainer's device tests; see {@code docs/DEVICE_INTERFACE.md} for the evidence level of each.
 */
public final class Keys {
    private Keys() { }

    // ---- TV settings: picture ----
    public static final int SET_PICTURE_MODE = 0xe, GET_PICTURE_MODE = 0x3f6;   // write with argument 0, read with -1
    public static final int SET_BRIGHTNESS = 0x8, GET_BRIGHTNESS = 0x3f0;      // "black level" on KD11CN
    public static final int SET_CONTRAST = 0x9, GET_CONTRAST = 0x3f1;
    public static final int SET_HUE = 0xa, GET_HUE = 0x3f2;
    public static final int SET_SHARPNESS = 0xb, GET_SHARPNESS = 0x3f3;
    public static final int SET_SATURATION = 0xc, GET_SATURATION = 0x3f4;
    public static final int SET_COLOR_TEMP = 0xd, GET_COLOR_TEMP = 0x3f5;
    public static final int SET_MEMC = 0xf, GET_MEMC = 0x3f7;
    public static final int SET_NOISE_REDUCTION = 0x10, GET_NOISE_REDUCTION = 0x3f8;
    public static final int SET_WB_RED_GAIN = 0x12, GET_WB_RED_GAIN = 0x3fa;
    public static final int SET_WB_GREEN_GAIN = 0x13, GET_WB_GREEN_GAIN = 0x3fb;
    public static final int SET_WB_BLUE_GAIN = 0x14, GET_WB_BLUE_GAIN = 0x3fc;
    public static final int SET_GAMMA = 0x30, GET_GAMMA = 0x418;
    public static final int SET_DYNAMIC_CONTRAST = 0x31, GET_DYNAMIC_CONTRAST = 0x419;
    public static final int SET_AISR = 0x3b, GET_AISR = 0x423;                 // AI super resolution
    public static final int SET_HIGH_REFRESH = 0x40, GET_HIGH_REFRESH = 0x428;
    public static final int SET_COLOR_SPACE = 0x41, GET_COLOR_SPACE = 0x429;   // colour gamut
    public static final int LOCAL_CONTRAST = 0x501;                            // same key to read and write
    public static final int HDR_TONE_MAPPING = 0x502;
    public static final int RESET_PICTURE_MODE = 0x503;
    public static final int DE_CONTOUR = 0x504;                                // "smooth gradation"
    public static final int AI_PICTURE_ENGINE = 0x507;
    public static final int DARK_DETAIL = 0x580;                               // "shadow detail"
    public static final int AI_ZONE_CONTRAST = 0x581;
    public static final int CCT = 0x584;                                       // colour temperature in kelvin
    public static final int DUV = 0x585;                                       // string: Duv as a decimal ("-0.012")
    public static final int DV_SCREEN_PARAM = 0x561;                           // string "size:gain" (Dolby Vision)
    public static final int HDR_SCREEN_PARAM = 0x564;                          // string "size:gain" (HDR dynamic mapping)
    public static final int SET_COLOR_RANGE = 0x18, GET_COLOR_RANGE = 0x400;   // 0 full, 1 limited, 2 auto
    public static final int HUE_RED = 0x521, SAT_RED = 0x511;                  // +1 per colour: R G B C M Y skin
    public static final int GET_HDR_STATUS = 0x3f9;                            // read with argument 1
    public static final int SET_COLOR_TEMP_AUTO = 0x29, GET_COLOR_TEMP_AUTO = 0x411;

    // ---- TV settings: input source (vendor enum ordinal: 0 home/storage, 1 HDMI 1, 4 HDMI 2) ----
    public static final int SET_INPUT_SOURCE = 0x2, GET_INPUT_SOURCE = 0x3ea, GET_INPUT_STATE = 0x415;

    // ---- TV settings: low latency / gaming ----
    public static final int GET_LOW_LATENCY_ACTIVE = 0x40f;
    public static final int AUTO_LOW_LATENCY_MODE = 0x540;    // 0 off, 1 game devices, 2 all HDMI
    public static final int AUTO_LOW_LATENCY_LEVEL = 0x541;   // 1 normal, 2 ultra
    public static final int STREAM_LOW_LATENCY = 0x543;
    public static final int GAME_LOW_LATENCY = 0x570;

    // ---- TV settings: 3D, HDMI ----
    public static final int SET_3D_MODE = 0x1, GET_3D_MODE = 0x3e9;           // 0 off, 1 SBS, 2 TB, 3 auto/frame packing
    public static final int SET_3D_LR_SWAP = 0x5, GET_3D_LR_SWAP = 0x3ed;
    public static final int GET_FRAME_PACKING_SOURCE = 0x550;
    public static final int SET_HDMI_CEC = 0x7, GET_HDMI_CEC = 0x3ef;
    public static final int SET_HDMI_ARC = 0x22, GET_HDMI_ARC = 0x40a;

    // ---- TV settings: sound ----
    public static final int SET_SOUND_MODE = 0x1b, GET_SOUND_MODE = 0x403;
    public static final int SET_BASS = 0x19, GET_BASS = 0x401;
    public static final int SET_TREBLE = 0x1a, GET_TREBLE = 0x402;
    public static final int SET_BALANCE = 0x1c, GET_BALANCE = 0x404;
    public static final int SET_SURROUND = 0x20, GET_SURROUND = 0x408;
    public static final int SET_SPDIF_DELAY = 0x2b, GET_SPDIF_DELAY = 0x413;

    // ---- DLP ----
    public static final int DLP_FW_VERSION = 0x7e, DLP_MODEL = 0x7f;           // strings
    public static final int DLP_ANTI_RAINBOW = 0x20a;
    /** IMAX mode (0/1), same key to read and write. */
    public static final int DLP_IMAX = 0x183;
    public static final int DLP_APERTURE_GEARS = 0x212;                       // number of iris positions
    public static final int DLP_APERTURE_GEAR = 0x213;
    public static final int DLP_DYNAMIC_IRIS = 0x214;
    public static final int DLP_AI_DBL = 0x380;                               // AI Dynamic Black Level 2.0
    public static final int DLP_GLOBAL_DIMMING = 0x381;
    public static final int DLP_CONTRAST_AUTO = 0x3b1;
    public static final int DLP_LIGHT_MODE = 0x64;                            // brightness preset; -1 = manual level
    public static final int DLP_LIGHT_LEVEL = 0x200;                          // manual brightness 0..100 (stock: 10 levels)
    public static final int DLP_EXTREME_MEMC = 0x3b3;

    // ---- Settings.System keys written by the firmware (read-only for us) ----
    public static final String SYS_DYNAMIC_BLACK = "dynamic_black_enabled";
    public static final String SYS_AUTO_HIGH_REFRESH = "jmgo_auto_high_refresh_rate";

    /** Picture modes (value = ordinal of the firmware enum). */
    public static final int PM_DYNAMIC = 0, PM_STANDARD = 1, PM_SOFT = 2, PM_USER = 3, PM_GAME = 4, PM_AUTO = 5,
        PM_PC = 6, PM_VIVID = 7, PM_NATURAL = 8, PM_SPORTS = 9, PM_USER1 = 10, PM_OFFICE = 12, PM_CINEMA = 13,
        PM_MOVIE = 14, PM_AI = 15, PM_STANDARD_OVERLAP = 16, PM_GAME_OVERLAP = 17, PM_OFFICE_OVERLAP = 18;
}
