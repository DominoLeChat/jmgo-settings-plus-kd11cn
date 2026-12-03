/*
 * Settings+ audio bridge: the MediaTek dialogue enhancer of the projector's audio chip.
 *
 * The level (0 off, 1 low, 2 medium, 3 high) lives in the chip's configuration, reached through the vendor
 * library vendor.mediatek.api.mtktvapi-aidl-client.so, which has no Java interface. This library loads it
 * at run time and calls two of its functions:
 *   int a_mtktvapi_config_get_value(int path, const char *name, int *value);
 *   int a_mtktvapi_config_set_value(int path, const char *name, int value, int flags);
 * with path 0xffff, name "g_audio__dialogue_enhancer" and flags 3 (both return 0 on success).
 * Nothing of the vendor library is included here: if it is missing, every call returns an error code.
 *
 * Java side: org.settingsplus.extra.DialogueEnhancer (static native int nativeGet(), nativeSet(int)).
 * No libc headers: it builds with any clang (--target=aarch64-linux-android -nostdlib) against stub
 * libdl.so, so it needs no NDK. Calls are serialised by the Java side.
 *
 * SPDX-License-Identifier: Apache-2.0 (same licence as the rest of Settings+)
 */

extern void *dlopen(const char *file, int mode);
extern void *dlsym(void *handle, const char *name);

#define RTLD_NOW 2
#define CONFIG_PATH 0xffff
#define SET_FLAGS 3

enum { E_NO_LIBRARY = -201, E_NO_SYMBOLS = -203, E_GET = -204, E_RANGE = -205, E_ARG = -206 };

typedef int (*get_fn)(int, const char *, int *);
typedef int (*set_fn)(int, const char *, int, int);

static const char LIBRARY[] = "vendor.mediatek.api.mtktvapi-aidl-client.so";
static const char NAME[] = "g_audio__dialogue_enhancer";

static get_fn config_get;
static set_fn config_set;
static int tried;

static int prepare(void) {
    if (config_get && config_set) return 0;
    if (tried) return E_NO_LIBRARY;
    tried = 1;
    void *h = dlopen(LIBRARY, RTLD_NOW);
    if (!h) return E_NO_LIBRARY;
    config_get = (get_fn) dlsym(h, "a_mtktvapi_config_get_value");
    config_set = (set_fn) dlsym(h, "a_mtktvapi_config_set_value");
    if (!config_get || !config_set) { config_get = 0; config_set = 0; return E_NO_SYMBOLS; }
    return 0;
}

/* Returns the level 0..3, or a negative error code. */
int Java_org_settingsplus_extra_DialogueEnhancer_nativeGet(void *env, void *cls) {
    (void) env; (void) cls;
    int rc = prepare();
    if (rc) return rc;
    int value = -1;
    if (config_get(CONFIG_PATH, NAME, &value) != 0) return E_GET;
    return value >= 0 && value <= 3 ? value : E_RANGE;
}

/* Returns 0 on success, else the library's code or a negative error code. */
int Java_org_settingsplus_extra_DialogueEnhancer_nativeSet(void *env, void *cls, int level) {
    (void) env; (void) cls;
    if (level < 0 || level > 3) return E_ARG;
    int rc = prepare();
    if (rc) return rc;
    return config_set(CONFIG_PATH, NAME, level, SET_FLAGS);
}
