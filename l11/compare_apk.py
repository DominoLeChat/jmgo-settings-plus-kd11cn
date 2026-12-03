#!/usr/bin/env python3
"""Compare two APKs entry by entry (name + SHA-256 of the uncompressed bytes), ignoring META-INF/ (signature).
usage: tools_compare_apk.py A.apk B.apk   |   tools_compare_apk.py --list A.apk > entries.sha256"""
import sys,zipfile,hashlib
def ent(p):
    z=zipfile.ZipFile(p); return {i.filename:hashlib.sha256(z.read(i.filename)).hexdigest() for i in z.infolist() if not i.filename.startswith('META-INF/') and not i.is_dir()}
if sys.argv[1]=='--list':
    for k,v in sorted(ent(sys.argv[2]).items()): print(v,k)
    sys.exit(0)
a=ent(sys.argv[1]); b=ent(sys.argv[2]) if sys.argv[2].endswith('.apk') else {l.split(' ',1)[1].rstrip('\n'):l.split(' ',1)[0] for l in open(sys.argv[2])}
d=[k for k in set(a)|set(b) if a.get(k)!=b.get(k)]
print(f'entries A={len(a)} B={len(b)} different={len(d)}')
for k in sorted(d)[:20]: print('  DIFF',k)
sys.exit(1 if d else 0)
