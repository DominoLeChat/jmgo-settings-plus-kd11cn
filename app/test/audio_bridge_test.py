"""Loads the x86_64 build of app/native/audio_bridge.c with a fake vendor library and checks the calls."""
import ctypes, sys
lib = ctypes.CDLL(sys.argv[1])
get, put = lib.Java_org_settingsplus_extra_DialogueEnhancer_nativeGet, lib.Java_org_settingsplus_extra_DialogueEnhancer_nativeSet
get.argtypes = [ctypes.c_void_p, ctypes.c_void_p]; put.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_int]
fails = 0
def check(ok, what):
    global fails
    print(("PASS " if ok else "FAIL ") + what); fails += 0 if ok else 1
check(get(None, None) == 1, "audio bridge: reads the level")
check(put(None, None, 3) == 0 and get(None, None) == 3, "audio bridge: writes the level")
check(put(None, None, 4) == -206 and put(None, None, -1) == -206 and get(None, None) == 3, "audio bridge: refuses levels outside 0-3")
print("ALL PASS" if fails == 0 else "%d FAILED" % fails); sys.exit(1 if fails else 0)
