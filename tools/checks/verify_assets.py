#!/usr/bin/env python3
"""Asset/resource-name check: file names used by code (Lottie, AssetManager, raw) must exist in the tree."""
import os,re,sys,collections
root=sys.argv[1]; SUBS=sorted(d for d in os.listdir(root) if d.startswith('smali'))
assets=set()
for dp,dn,fn in os.walk(root+'/assets'):
    for f in fn: assets.add(os.path.relpath(os.path.join(dp,f),root+'/assets'))
raw=set()
for dp,dn,fn in os.walk(root+'/res'):
    if os.path.basename(dp).startswith('raw'):
        for f in fn: raw.add(os.path.splitext(f)[0])
EXT=r'(?:json|mp3|wav|ogg|png|jpg|jpeg|webp|ttf|otf|xml|html|js|css|txt|bin|dat|svg|gif|mp4|lottie|zip|yaml|ini)'
PAT=re.compile(r'const-string(?:/jumbo)? [vp]\d+, "([A-Za-z0-9_\-./]+\.'+EXT+')"')
miss=collections.defaultdict(set); n=0
for sub in SUBS:
    for dp,dn,fn in os.walk(os.path.join(root,sub)):
        for f in fn:
            if not f.endswith('.smali'): continue
            t=open(os.path.join(dp,f),encoding='utf-8',errors='ignore').read()
            if 'asset' not in t.lower() and 'Lottie' not in t and 'lottie' not in t and 'Anim' not in t and 'openRawResource' not in t: continue
            for m in PAT.finditer(t):
                s=m.group(1)
                if s.startswith('/') or s.count('.')>3 or '/' in s and not re.match(r'^(white|quick_actions|dark|blue|gray|lottie|images|fonts|gif|anim)',s): continue
                n+=1
                base=os.path.basename(s)
                ok = s in assets or ('white/'+s) in assets or s.replace('white/','') in assets or os.path.splitext(base)[0] in raw
                if not ok: miss[s].add(f[:-6])
print("asset-like names referenced:",n,"| missing:",len(miss))
for s,w in sorted(miss.items()): print("  ",s,"<-",sorted(w)[:3])
