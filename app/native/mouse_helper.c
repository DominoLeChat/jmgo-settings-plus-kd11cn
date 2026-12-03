/*
 * Settings+ air-mouse helper: a tiny virtual mouse for the projector.
 *
 * Android only shows its own mouse pointer, and only routes hover/click/scroll like a real mouse, for an
 * input device created by the kernel. Apps cannot create one (/dev/uinput belongs to the system), so
 * Settings+ asks the projector's own system service to start this program, which then:
 *   1. creates a relative mouse with /dev/uinput ("Settings+ air mouse": left/right buttons, wheel);
 *   2. listens on the abstract Unix socket "settingsplus_mouse_v1" and accepts exactly one client whose
 *      Linux uid is the one given with --allow-uid (the Settings+ app), checked with SO_PEERCRED;
 *   3. turns 5-byte messages from that client into input events;
 *   4. removes the device and exits when the client disconnects, sends 'Q', or nobody connects in 10 s.
 *
 * Message: 1 byte type, then two little-endian int16 a, b.
 *   'M' move by (a, b) pixels   'B' button a (1 left, 2 right) pressed if b != 0   'W' wheel a notches
 *   'Q' quit
 *
 * No libc: raw Linux system calls, so it builds with any clang (--target=aarch64-linux-none, -nostdlib)
 * and runs unchanged on any Android version. --dry-run skips /dev/uinput and prints the events (tests).
 *
 * SPDX-License-Identifier: Apache-2.0 (same licence as the rest of Settings+)
 */

typedef unsigned long size_t;
typedef long ssize_t;
typedef unsigned short u16;
typedef unsigned int u32;

#if defined(__aarch64__)
enum { SYS_ioctl = 29, SYS_openat = 56, SYS_close = 57, SYS_read = 63, SYS_write = 64, SYS_exit_group = 94,
       SYS_setsid = 157, SYS_umask = 166, SYS_socket = 198, SYS_bind = 200, SYS_listen = 201, SYS_accept = 202,
       SYS_setsockopt = 208, SYS_getsockopt = 209, SYS_clone = 220 };
static long sys6(long n, long a, long b, long c, long d, long e, long f) {
    register long x8 __asm__("x8") = n;
    register long x0 __asm__("x0") = a; register long x1 __asm__("x1") = b; register long x2 __asm__("x2") = c;
    register long x3 __asm__("x3") = d; register long x4 __asm__("x4") = e; register long x5 __asm__("x5") = f;
    __asm__ volatile("svc #0" : "+r"(x0) : "r"(x8), "r"(x1), "r"(x2), "r"(x3), "r"(x4), "r"(x5) : "memory", "cc");
    return x0;
}
__asm__(".globl _start\n_start:\n mov x0, sp\n bl start_c\n");
#elif defined(__x86_64__)
/* Host build, only for the tests in app/test. */
enum { SYS_read = 0, SYS_write = 1, SYS_close = 3, SYS_ioctl = 16, SYS_socket = 41, SYS_accept = 43,
       SYS_bind = 49, SYS_listen = 50, SYS_setsockopt = 54, SYS_getsockopt = 55, SYS_exit_group = 231,
       SYS_setsid = 112, SYS_umask = 95, SYS_openat = 257, SYS_clone = 56 };
static long sys6(long n, long a, long b, long c, long d, long e, long f) {
    long ret;
    register long r10 __asm__("r10") = d; register long r8 __asm__("r8") = e; register long r9 __asm__("r9") = f;
    __asm__ volatile("syscall" : "=a"(ret) : "a"(n), "D"(a), "S"(b), "d"(c), "r"(r10), "r"(r8), "r"(r9)
                     : "rcx", "r11", "memory");
    return ret;
}
__asm__(".globl _start\n_start:\n mov %rsp, %rdi\n and $-16, %rsp\n call start_c\n");
#else
#error "unsupported architecture"
#endif

#define sys3(n, a, b, c) sys6(n, (long)(a), (long)(b), (long)(c), 0, 0, 0)

static void quit(int code) { for (;;) sys3(SYS_exit_group, code, 0, 0); }

/* The compiler may emit calls to these for struct copies. */
void *memset(void *d, int v, size_t n) { unsigned char *p = d; while (n--) *p++ = (unsigned char)v; return d; }
void *memcpy(void *d, const void *s, size_t n) { unsigned char *p = d; const unsigned char *q = s; while (n--) *p++ = *q++; return d; }

static size_t slen(const char *s) { size_t n = 0; while (s[n]) n++; return n; }
static int same(const char *a, const char *b) { while (*a && *a == *b) { a++; b++; } return *a == *b; }
static long number(const char *s) {
    long v = 0; if (!*s) return -1;
    for (; *s; s++) { if (*s < '0' || *s > '9' || v > 100000000) return -1; v = v * 10 + (*s - '0'); }
    return v;
}
static void say(const char *s) { sys3(SYS_write, 1, s, slen(s)); }
static void say_num(long v) {
    char b[24]; int i = 23; int neg = v < 0; unsigned long u = neg ? -(unsigned long)v : (unsigned long)v;
    b[i] = 0; do { b[--i] = (char)('0' + u % 10); u /= 10; } while (u);
    if (neg) b[--i] = '-';
    say(b + i);
}

/* ---- uinput ---------------------------------------------------------------------------------------- */
enum { EV_SYN = 0, EV_KEY = 1, EV_REL = 2, SYN_REPORT = 0, REL_X = 0, REL_Y = 1, REL_WHEEL = 8,
       BTN_LEFT = 0x110, BTN_RIGHT = 0x111 };
#define UI_SET_EVBIT  0x40045564UL
#define UI_SET_KEYBIT 0x40045565UL
#define UI_SET_RELBIT 0x40045566UL
#define UI_DEV_CREATE  0x5501UL
#define UI_DEV_DESTROY 0x5502UL

struct input_event { long sec, usec; u16 type, code; int value; };
struct uinput_user_dev { char name[80]; u16 bustype, vendor, product, version; u32 ff_effects_max;
                         int absmax[64], absmin[64], absfuzz[64], absflat[64]; };

static int dry;
static int ufd = -1;

static void emit(int type, int code, int value) {
    if (dry) {
        say(type == EV_REL ? "rel " : type == EV_KEY ? "key " : "syn "); say_num(code); say(" "); say_num(value); say("\n");
        return;
    }
    struct input_event e; memset(&e, 0, sizeof e);
    e.type = (u16)type; e.code = (u16)code; e.value = value;
    sys3(SYS_write, ufd, &e, sizeof e);
}

static int create_mouse(void) {
    if (dry) return 0;
    ufd = (int)sys6(SYS_openat, -100 /* AT_FDCWD */, (long)"/dev/uinput", 01 | 04000 /* O_WRONLY|O_NONBLOCK */, 0, 0, 0);
    if (ufd < 0) return -1;
    if (sys3(SYS_ioctl, ufd, UI_SET_EVBIT, EV_KEY) < 0 || sys3(SYS_ioctl, ufd, UI_SET_EVBIT, EV_REL) < 0
        || sys3(SYS_ioctl, ufd, UI_SET_EVBIT, EV_SYN) < 0 || sys3(SYS_ioctl, ufd, UI_SET_KEYBIT, BTN_LEFT) < 0
        || sys3(SYS_ioctl, ufd, UI_SET_KEYBIT, BTN_RIGHT) < 0 || sys3(SYS_ioctl, ufd, UI_SET_RELBIT, REL_X) < 0
        || sys3(SYS_ioctl, ufd, UI_SET_RELBIT, REL_Y) < 0 || sys3(SYS_ioctl, ufd, UI_SET_RELBIT, REL_WHEEL) < 0) return -1;
    struct uinput_user_dev d; memset(&d, 0, sizeof d);
    const char *name = "Settings+ air mouse";
    for (size_t i = 0; name[i] && i < sizeof d.name - 1; i++) d.name[i] = name[i];
    d.bustype = 0x06 /* BUS_VIRTUAL */; d.vendor = 0x5350; d.product = 0x0001; d.version = 1;
    if (sys3(SYS_write, ufd, &d, sizeof d) != (long)sizeof d) return -1;
    if (sys3(SYS_ioctl, ufd, UI_DEV_CREATE, 0) < 0) return -1;
    return 0;
}

static void remove_mouse(void) {
    if (ufd < 0) return;
    emit(EV_KEY, BTN_LEFT, 0); emit(EV_KEY, BTN_RIGHT, 0); emit(EV_SYN, SYN_REPORT, 0);
    sys3(SYS_ioctl, ufd, UI_DEV_DESTROY, 0);
    sys3(SYS_close, ufd, 0, 0);
    ufd = -1;
}

/* ---- socket ---------------------------------------------------------------------------------------- */
enum { AF_UNIX = 1, SOCK_STREAM = 1, SOL_SOCKET = 1, SO_PEERCRED = 17, SO_RCVTIMEO = 20 };
static const char SOCKET_NAME[] = "settingsplus_mouse_v1";

struct sockaddr_un { u16 family; char path[108]; };
struct ucred { int pid; u32 uid; u32 gid; };
struct timeval { long sec, usec; };

static int read_full(int fd, unsigned char *b, int n) {
    int got = 0;
    while (got < n) { long r = sys3(SYS_read, fd, b + got, n - got); if (r <= 0) return -1; got += (int)r; }
    return 0;
}

static void serve(int c) {
    unsigned char m[5];
    while (read_full(c, m, 5) == 0) {
        int a = (short)(m[1] | (m[2] << 8)), b = (short)(m[3] | (m[4] << 8));
        switch (m[0]) {
            case 'M': if (a) emit(EV_REL, REL_X, a); if (b) emit(EV_REL, REL_Y, b); emit(EV_SYN, SYN_REPORT, 0); break;
            case 'B': if (a == 1 || a == 2) { emit(EV_KEY, a == 1 ? BTN_LEFT : BTN_RIGHT, b != 0); emit(EV_SYN, SYN_REPORT, 0); } break;
            case 'W': if (a) { emit(EV_REL, REL_WHEEL, a); emit(EV_SYN, SYN_REPORT, 0); } break;
            case 'Q': return;
            default: return; /* unknown message: stop rather than guess */
        }
    }
}

long start_c(long *sp) {
    int argc = (int)sp[0]; char **argv = (char **)(sp + 1);
    long allow = -1; int foreground = 0;
    for (int i = 1; i < argc; i++) {
        if (same(argv[i], "--allow-uid") && i + 1 < argc) allow = number(argv[++i]);
        else if (same(argv[i], "--dry-run")) { dry = 1; foreground = 1; }
        else if (same(argv[i], "--foreground")) foreground = 1;
        else { say("usage: --allow-uid UID [--foreground] [--dry-run]\n"); quit(64); }
    }
    if (allow < 10000) { say("--allow-uid must be an app uid (>= 10000)\n"); quit(64); }

    int s = (int)sys3(SYS_socket, AF_UNIX, SOCK_STREAM, 0);
    if (s < 0) quit(70);
    struct sockaddr_un addr; memset(&addr, 0, sizeof addr);
    addr.family = AF_UNIX;
    for (size_t i = 0; i < sizeof SOCKET_NAME - 1; i++) addr.path[1 + i] = SOCKET_NAME[i]; /* abstract: path[0] = 0 */
    long alen = 2 + 1 + (long)(sizeof SOCKET_NAME - 1);
    if (sys3(SYS_bind, s, &addr, alen) < 0) quit(0);  /* already running: nothing to do */
    if (sys3(SYS_listen, s, 1, 0) < 0) quit(70);
    struct timeval tv = { 10, 0 };
    sys6(SYS_setsockopt, s, SOL_SOCKET, SO_RCVTIMEO, (long)&tv, sizeof tv, 0);

    if (!foreground) {
        /* Detach from the caller: fork (clone with SIGCHLD), new session, no inherited stdio. */
        long pid = sys6(SYS_clone, 17 /* SIGCHLD */, 0, 0, 0, 0, 0);
        if (pid < 0) quit(71);
        if (pid > 0) quit(0);
        sys3(SYS_setsid, 0, 0, 0);
        sys3(SYS_umask, 077, 0, 0);
        sys3(SYS_close, 0, 0, 0); sys3(SYS_close, 1, 0, 0); sys3(SYS_close, 2, 0, 0);
    }
    if (dry) say("listening\n");

    for (int tries = 0; tries < 3; tries++) {
        int c = (int)sys3(SYS_accept, s, 0, 0);
        if (c < 0) break;                                       /* nobody came within 10 s */
        struct ucred cred; u32 clen = sizeof cred; memset(&cred, 0, sizeof cred);
        if (sys6(SYS_getsockopt, c, SOL_SOCKET, SO_PEERCRED, (long)&cred, (long)&clen, 0) < 0 || (long)cred.uid != allow) {
            if (dry) say("refused\n");
            sys3(SYS_close, c, 0, 0);
            continue;                                           /* wrong app: ignore it */
        }
        sys3(SYS_close, s, 0, 0);
        unsigned char ok = (unsigned char)(create_mouse() == 0 ? 'K' : 'E');
        sys3(SYS_write, c, &ok, 1);
        if (ok == 'K') serve(c);
        remove_mouse();
        sys3(SYS_close, c, 0, 0);
        if (dry) say("bye\n");
        quit(ok == 'K' ? 0 : 2);
    }
    quit(1);
    return 0;
}
