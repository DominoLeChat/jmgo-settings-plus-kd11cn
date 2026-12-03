/* Fake vendor library for the audio bridge test: keeps one value, logs the arguments. */
#include <stdio.h>
#include <string.h>
static int level = 1;
int a_mtktvapi_config_get_value(int path, const char *name, int *value) {
    if (path != 0xffff || strcmp(name, "g_audio__dialogue_enhancer")) return 7;
    *value = level; return 0;
}
int a_mtktvapi_config_set_value(int path, const char *name, int value, int flags) {
    if (path != 0xffff || strcmp(name, "g_audio__dialogue_enhancer") || flags != 3) return 9;
    level = value; return 0;
}
