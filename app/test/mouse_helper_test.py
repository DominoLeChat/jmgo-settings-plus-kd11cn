#!/usr/bin/env python3
"""Host test of app/native/mouse_helper.c (x86_64 build, --dry-run): protocol, uid check, exit codes."""
import os, socket, struct, subprocess, sys, time

exe = sys.argv[1]
uid = os.getuid()
fails = 0

def check(name, ok):
    global fails
    print(("PASS " if ok else "FAIL ") + name)
    if not ok: fails += 1

def connect():
    for _ in range(50):
        try:
            s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
            s.connect("\0settingsplus_mouse_v1")
            return s
        except OSError:
            time.sleep(0.05)
    raise RuntimeError("helper not listening")

def msg(t, a, b=0): return t.encode() + struct.pack("<hh", a, b)

# 1. bad arguments
r = subprocess.run([exe], capture_output=True)
check("refuses a missing uid", r.returncode == 64)
r = subprocess.run([exe, "--allow-uid", "1000"], capture_output=True)
check("refuses a system uid", r.returncode == 64)

# 2. right uid: events are translated, then 'Q' ends it. As root, the client runs as uid 10001.
CLIENT = r"""
import socket, struct, sys, time
def msg(t, a, b=0): return t.encode() + struct.pack("<hh", a, b)
for _ in range(50):
    try:
        s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM); s.connect("\0settingsplus_mouse_v1"); break
    except OSError: time.sleep(0.05)
sys.stdout.write(s.recv(1).decode())
s.sendall(msg("M", 5, -3) + msg("B", 1, 1) + msg("B", 1, 0) + msg("W", -1) + msg("Q", 0))
"""
app_uid = uid if uid >= 10000 else 10001
drop = None if uid >= 10000 else (lambda: (os.setgid(app_uid), os.setuid(app_uid)))
p = subprocess.Popen([exe, "--allow-uid", str(app_uid), "--dry-run"], stdout=subprocess.PIPE)
c = subprocess.run([sys.executable, "-I", "-c", CLIENT], capture_output=True, preexec_fn=drop, timeout=10)
out = p.communicate(timeout=5)[0].decode()
check("ack", c.stdout == b"K")
check("move", "rel 0 5\nrel 1 -3\nsyn 0 0\n" in out)
check("click", "key 272 1\nsyn 0 0\nkey 272 0\n" in out)
check("wheel", "rel 8 -1\n" in out)
check("exit 0", p.returncode == 0)

if uid < 10000:
    # A client with another uid (root here) must be refused.
    p = subprocess.Popen([exe, "--allow-uid", str(app_uid), "--dry-run"], stdout=subprocess.PIPE)
    s = connect(); s.settimeout(2)
    try: got = s.recv(1)
    except OSError: got = b""
    check("other uid refused", got == b"")
    p.kill(); p.wait()
    check("refused logged", "refused" in p.stdout.read().decode())

# 3. second instance exits at once (socket name taken) — start one, then another
p = subprocess.Popen([exe, "--allow-uid", "10000", "--dry-run"], stdout=subprocess.PIPE)
time.sleep(0.2)
r = subprocess.run([exe, "--allow-uid", "10000", "--dry-run"], capture_output=True, timeout=5)
check("single instance", r.returncode == 0 and b"listening" not in r.stdout)
p.kill(); p.wait()

print("ALL PASS" if fails == 0 else f"{fails} FAILED")
sys.exit(1 if fails else 0)
