#!/usr/bin/env python3
"""Static smali linker check: classes, methods (name+descriptor), fields (name+type) referenced from smali must exist
in the target class or its super-classes/interfaces (application classes = those present in the tree)."""
import os,re,sys,collections
root=sys.argv[1]; limit=int(sys.argv[2]) if len(sys.argv)>2 else 60
OUT=sys.argv[3] if len(sys.argv)>3 else None
BASE=sys.argv[4] if len(sys.argv)>4 else None
SUBS=sorted(d for d in os.listdir(root) if d.startswith('smali'))
EXT=('Landroid/','Ljava/','Ljavax/','Ldalvik/','Lorg/json/','Lorg/xmlpull/','Lorg/w3c/','Lorg/xml/','Lcom/android/','Llibcore/','Lsun/','Lorg/apache/http/','Lcom/jmgo/middleware/','Lcom/mediatek/','Lcom/jmgo/os/','Lcom/jmgo/shark/','Lorg/ccil/','Lorg/kxml2/','Ljunit/','Lcom/google/android/gms/')
classes={}
CLS=re.compile(r'^\.class[^\n]*? (L[^;\s]+;)',re.M)
SUP=re.compile(r'^\.super (L[^;]+;)',re.M); IMP=re.compile(r'^\.implements (L[^;]+;)',re.M)
MET=re.compile(r'^\.method ([^\n]*?)([^\s(]+)(\([^\n)]*\)\S+)\s*$',re.M)
FLD=re.compile(r'^\.field ([^\n]*?)([^\s:=]+):(\S+?)(?:\s*=.*)?$',re.M)
for sub in SUBS:
    for dp,dn,fn in os.walk(os.path.join(root,sub)):
        for f in fn:
            if not f.endswith('.smali'): continue
            p=os.path.join(dp,f); t=open(p,encoding='utf-8',errors='ignore').read()
            m=CLS.search(t)
            if not m: continue
            n=m.group(1); s=SUP.search(t)
            meths={}; 
            for mm in MET.finditer(t): meths[(mm.group(2),mm.group(3))]=mm.group(1)
            flds={}
            for ff in FLD.finditer(t): flds[(ff.group(2),ff.group(3))]=ff.group(1)
            classes[n]=dict(sup=s.group(1) if s else None,ifs=IMP.findall(t),m=meths,f=flds,path=p,text=t)
import os as _os
FWROOT=_os.environ.get('FWROOT','')   # optional: decoded firmware framework smali (not shipped)
fwc={}
if os.path.isdir(FWROOT):
    for dp,dn,fn in os.walk(FWROOT):
        for f in fn:
            if not f.endswith('.smali'): continue
            t=open(os.path.join(dp,f),encoding='utf-8',errors='ignore').read()
            m=CLS.search(t)
            if not m: continue
            sp=SUP.search(t)
            fwc[m.group(1)]=dict(sup=sp.group(1) if sp else None,ifs=IMP.findall(t),m={(a.group(2),a.group(3)):a.group(1) for a in MET.finditer(t)},f={(a.group(2),a.group(3)):a.group(1) for a in FLD.finditer(t)})
def ext(c): return c.startswith(EXT)
def chain(c,seen=None):
    seen=seen if seen is not None else set()
    if c in seen: return
    seen.add(c); yield c
    k=classes.get(c) or fwc.get(c)
    if not k: return
    if k['sup']: yield from chain(k['sup'],seen)
    for i in k['ifs']: yield from chain(i,seen)
fw_m=set(); fw_f=set()
INV=re.compile(r'invoke-(\w+)(?:/range)? \{[^}]*\}, (\[*L[^;]+;|\[+[A-Z])->([^\s(]+)(\([^\n)]*\)\S+)')
FIELD=re.compile(r'\b[is](?:get|put)[-\w]* [vp]\d+, (?:[vp]\d+, )?(\[*L[^;]+;)->([^\s:]+):(\S+)')
TYPEREF=re.compile(r'(?:new-instance|check-cast|instance-of|const-class) [vp]\d+, (?:[vp]\d+, )?(\[*L[^;]+;)')
errs=collections.OrderedDict(); counts=collections.Counter()
def err(kind,where,what):
    counts[kind]+=1; errs.setdefault((kind,what),[]).append(where)
# pass 1: framework member sets (calls on non-app classes)
for n,k in classes.items():
    for m in INV.finditer(k['text']):
        c=m.group(2).lstrip('[')
        if c not in classes: fw_m.add((m.group(3),m.group(4)))
    for m in FIELD.finditer(k['text']):
        c=m.group(1).lstrip('[')
        if c not in classes: fw_f.add((m.group(2),m.group(3)))
for n,k in classes.items():
    t=k['text']; where=n
    for m in TYPEREF.finditer(t):
        c=m.group(1).lstrip('[')
        if not c.startswith('L'): continue
        if c not in classes and not ext(c): err('MISSING_CLASS',where,c)
    for m in INV.finditer(t):
        c=m.group(2).lstrip('[')
        if not c.startswith('L'): continue
        name,desc=m.group(3),m.group(4)
        if c not in classes:
            if not ext(c): err('MISSING_CLASS',where,c)
            continue
        found=False; fwend=False
        for cc in chain(c):
            kk=classes.get(cc) or fwc.get(cc)
            if kk is None:
                fwend=True; continue
            if (name,desc) in kk['m']: found=True; break
        if not found:
            if fwend and (name,desc) in fw_m: continue   # inherited framework method
            if fwend and name in ('getClass','hashCode','equals','toString','clone','notify','notifyAll','wait','finalize'): continue
            err('MISSING_METHOD',where,'%s->%s%s'%(c,name,desc))
    for m in FIELD.finditer(t):
        c=m.group(1).lstrip('[')
        if c not in classes:
            if not ext(c) and c.startswith('L'): err('MISSING_CLASS',where,c)
            continue
        name,typ=m.group(2),m.group(3); found=False; fwend=False
        for cc in chain(c):
            kk=classes.get(cc) or fwc.get(cc)
            if kk is None: fwend=True; continue
            if (name,typ) in kk['f']: found=True; break
        if not found and not (fwend and (name,typ) in fw_f): err('MISSING_FIELD',where,'%s->%s:%s'%(c,name,typ))
# abstract-method implementation check (app abstract supers/interfaces)
def absmethods(c):
    out={}
    for cc in chain(c):
        kk=classes.get(cc)
        if not kk: continue
        for (n,d),fl in kk['m'].items():
            if 'abstract' in fl.split(): out[(n,d)]=cc
    return out
for n,k in classes.items():
    hdr=re.search(r'^\.class([^\n]*?) L',k['text'],re.M).group(1).split()
    if 'abstract' in hdr or 'interface' in hdr: continue
    for (nm,d),owner in absmethods(n).items():
        ok=any((nm,d) in classes[cc]['m'] and 'abstract' not in classes[cc]['m'][(nm,d)].split() for cc in chain(n) if cc in classes)
        if not ok: err('ABSTRACT_NOT_IMPLEMENTED',n,'%s %s%s (from %s)'%(n,nm,d,owner))
import json
keys=sorted(set("%s|%s"%(k,w) for (k,w) in errs))
if OUT: json.dump({"keys":keys,"where":{"%s|%s"%(k,w):sorted(set(v))[:6] for (k,w),v in errs.items()}},open(OUT,"w"))
base=set(json.load(open(BASE))["keys"]) if BASE else set()
new=[k for k in keys if k not in base]
print("classes:",len(classes),"| distinct errors:",len(keys),"| of which NOT in baseline:",len(new) if BASE else "n/a")
if BASE:
    wh=json.load(open(OUT))["where"] if OUT else {}
    for k in new[:limit]: print("NEW",k[:150],"<-",[x.split('/')[-1] for x in wh.get(k,[])][:2])
    if len(new)>limit: print("... (%d more)"%(len(new)-limit))
    sys.exit(0)
shown=0
for (kind,what),wh in errs.items():
    print(kind.ljust(24),what[:110],'<-',sorted(set(wh))[0].split('/')[-1][:50],'(+%d)'%(len(set(wh))-1) if len(set(wh))>1 else '')
    shown+=1
    if shown>=limit: print("... (%d more distinct)"%(len(errs)-limit)); break
