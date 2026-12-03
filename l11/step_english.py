# Step: force English resources (merge values-en into default, blank other language dirs), layout text, credits strings. Works only on the user-supplied base.
import os,re,sys,glob
SRC=sys.argv[1]; R=SRC+'/res'
BLOCK=re.compile(r'[ \t]*<(string|string-array|plurals)\b[^>]*\bname="([^"]+)"[^>]*?(?:/>|>.*?</\1>)[ \t]*\n?',re.S)
def blocks(t): return {(m.group(1),m.group(2)):m for m in BLOCK.finditer(t)}
def merge(default_p,en_p):
    d=open(default_p,encoding='utf-8').read(); e=open(en_p,encoding='utf-8').read()
    eb=blocks(e); out=[];pos=0;n=0
    for m in BLOCK.finditer(d):
        k=(m.group(1),m.group(2)); out.append(d[pos:m.start()])
        if k in eb: out.append(eb[k].group(0)); n+=1
        else: out.append(m.group(0))
        pos=m.end()
    out.append(d[pos:]); open(default_p,'w',encoding='utf-8').write(''.join(out)); return n
tot=0
for f in ('strings.xml','arrays.xml'):
    tot+=merge(f'{R}/values/{f}',f'{R}/values-en/{f}')
print('default entries replaced by values-en:',tot)
p=f'{R}/values/strings.xml'; t=open(p,encoding='utf-8').read()
if 'credits_title' not in t:
    t=t.replace('</resources>','    <string name="credits_title">Credits</string>\n    <string name="credits_value">Settings+ based on work by Avlaak and rrrr44; testing by Yurilla</string>\n</resources>')
    open(p,'w',encoding='utf-8').write(t)
names=lambda path:{(m.group(1),m.group(2)) for m in BLOCK.finditer(open(path,encoding='utf-8').read())}
dn=set()
for f in ('strings.xml','arrays.xml','plurals.xml'):
    if os.path.exists(f'{R}/values/{f}'): dn|=names(f'{R}/values/{f}')
LANG=re.compile(r'^values-(?:[a-z]{2,3}(?:-r[A-Z]{2,3})?|b\+[A-Za-z+0-9]+)$')
EN=re.compile(r'^values-en(?:-r[A-Z]{2,3})?$')
missing=set(); blanked=0
dirs=[d for d in sorted(os.listdir(R)) if LANG.match(d) and not EN.match(d)]
for d in dirs:
    for f in ('strings.xml','arrays.xml','plurals.xml'):
        p=f'{R}/{d}/{f}'
        if not os.path.exists(p): continue
        t=open(p,encoding='utf-8').read()
        for k in names(p):
            if k not in dn: missing.add((d,)+k)
        open(p,'w',encoding='utf-8').write(BLOCK.sub('',t)); blanked+=1
print('non-English language dirs blanked:',len(dirs),'files',blanked)
print('names only defined in a blanked locale (no default):',len(missing),sorted(missing)[:10])
for p in glob.glob(f'{R}/layout*/scroll_item_seekbar_layout_*.xml'):
    t=open(p,encoding='utf-8').read(); t2=t.replace('android:text="色温"','android:text="Color temp"')
    if t2!=t: open(p,'w',encoding='utf-8').write(t2)
bad=lambda s: re.search(r'[一-鿿Ѐ-ӿ]',s)
for f in ('strings.xml','arrays.xml','plurals.xml'):
    p=f'{R}/values/{f}'
    if os.path.exists(p):
        L=[l for l in open(p,encoding='utf-8') if bad(l)]
        print(f'default {f}: lines still CJK/Cyr:',len(L), [l.strip()[:70] for l in L[:4]])
