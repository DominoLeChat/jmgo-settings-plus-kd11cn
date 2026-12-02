#!/usr/bin/env python3
"""Type-level checks: (1) Observer<T> registered on a LiveData<U> must have T == U (from Signature annotations);
(2) check-cast target must be compatible with the following invokes on the cast register;
(3) Observer.onChanged cast target must equal its declared generic argument."""
import os,re,sys,collections
root=sys.argv[1]; limit=int(sys.argv[2]) if len(sys.argv)>2 else 40
SUBS=sorted(d for d in os.listdir(root) if d.startswith('smali'))
classes={}
CLS=re.compile(r'^\.class[^\n]*? (L[^;\s]+;)',re.M); SUP=re.compile(r'^\.super (L[^;]+;)',re.M); IMP=re.compile(r'^\.implements (L[^;]+;)',re.M)
SIG=re.compile(r'\.annotation system Ldalvik/annotation/Signature;\s*value = \{(.*?)\}\s*\.end annotation',re.S)
for sub in SUBS:
    for dp,dn,fn in os.walk(os.path.join(root,sub)):
        for f in fn:
            if not f.endswith('.smali'): continue
            p=os.path.join(dp,f); t=open(p,encoding='utf-8',errors='ignore').read(); m=CLS.search(t)
            if not m: continue
            hdr=t.split('\n.method')[0].split('\n.field')[0]
            sg=SIG.search(hdr); sig=''.join(re.findall(r'"([^"]*)"',sg.group(1))) if sg else ''
            classes[m.group(1)]=dict(t=t,sup=(SUP.search(t) or [None,None])[1] if SUP.search(t) else None,ifs=IMP.findall(t),sig=sig,path=p)
def targ(c,base):
    """generic arg of `base` as declared by class c's own signature (direct super/interface)"""
    k=classes.get(c)
    if not k or not k['sig']: return None
    m=re.search(re.escape(base[:-1])+r'<(L[^;<>]+;)>',k['sig'])
    return m.group(1) if m else None
def chain(c,seen=None):
    seen=seen if seen is not None else set()
    if c in seen or c not in classes: return
    seen.add(c); yield c
    k=classes[c]
    if k['sup']: yield from chain(k['sup'],seen)
    for i in k['ifs']: yield from chain(i,seen)
def obs_type(c):
    a=targ(c,'Landroidx/lifecycle/Observer;')
    if a: return a
    k=classes.get(c)
    if not k: return None
    m=re.search(r'\.method [^\n]*onChanged\(Ljava/lang/Object;\)V(.*?)\.end method',k['t'],re.S)
    if m:
        cm=re.search(r'check-cast [vp]\d+, (L[^;]+;)',m.group(1))
        if cm: return cm.group(1)
    return None
def livedata_arg(c):
    for cc in chain(c):
        for base in ('Lcom/jmgo/setting/base/BaseLiveData;','Landroidx/lifecycle/LiveData;','Landroidx/lifecycle/MutableLiveData;'):
            a=targ(cc,base)
            if a: return a
    return None
errs=collections.OrderedDict(); n_obs=0; n_cast=0
def err(k,w): errs.setdefault(k,[]).append(w)
OBS=re.compile(r'invoke-virtual \{([^}]*)\}, (L[^;]+;)->observe\(Landroidx/lifecycle/LifecycleOwner;Landroidx/lifecycle/Observer;\)V')
for c,k in classes.items():
    t=k['t']
    # (3) onChanged cast vs generic
    oa=targ(c,'Landroidx/lifecycle/Observer;')
    if oa:
        m=re.search(r'\.method [^\n]*onChanged\(Ljava/lang/Object;\)V(.*?)\.end method',t,re.S)
        if m:
            cm=re.search(r'check-cast [vp]\d+, (L[^;]+;)',m.group(1))
            if cm and cm.group(1)!=oa: err('OBSERVER_CAST_MISMATCH|%s declares Observer<%s> but casts to %s'%(c,oa,cm.group(1)),c)
    # (1) observe(...) sites
    for mm in re.finditer(r'\.method [^\n]*\n(.*?)\.end method',t,re.S):
        body=mm.group(1); lines=body.split('\n'); newinst={}; ty={}; lastret=None
        for i,l in enumerate(lines):
            mi_=re.match(r'\s*invoke-\w+(?:/range)? \{[^}]*\}, L[^;]+;->[^\s(]+\([^\n)]*\)(\S+)',l)
            if mi_: lastret=mi_.group(1)
            m=re.match(r'\s*move-result-object ([vp]\d+)',l)
            if m and lastret: ty[m.group(1)]=lastret
            m=re.match(r'\s*[is]get-object(?:/\w+)? ([vp]\d+), (?:[vp]\d+, )?L[^;]+;->[^\s:]+:(\S+)',l)
            if m: ty[m.group(1)]=m.group(2)
            m=re.match(r'\s*check-cast ([vp]\d+), (L[^;]+;)',l)
            if m: ty[m.group(1)]=m.group(2)
            m=re.match(r'\s*new-instance ([vp]\d+), (L[^;]+;)',l)
            if m: newinst[m.group(1)]=m.group(2); ty[m.group(1)]=m.group(2)
            m=re.match(r'\s*move-object(?:/\w+)? ([vp]\d+), ([vp]\d+)',l)
            if m and m.group(2) in newinst: newinst[m.group(1)]=newinst[m.group(2)]
            mo=OBS.search(l)
            if mo:
                regs=[x.strip() for x in mo.group(1).split(',')]
                if len(regs)>=3:
                    obs=newinst.get(regs[-1]); recv=ty.get(regs[0]) or mo.group(2)
                    if obs and obs in classes:
                        n_obs+=1
                        oa=obs_type(obs); la=livedata_arg(recv)
                        if oa and la and oa!=la: err('OBSERVER_TYPE_MISMATCH|%s: observe on %s (LiveData<%s>) with %s (Observer<%s>)'%(c,recv,la,obs,oa),c)
            # (2) check-cast followed by invoke on that register
            m=re.match(r'\s*check-cast ([vp]\d+), (L[^;]+;)',l)
            if m and m.group(2) in classes:
                reg,tg=m.group(1),m.group(2); n_cast+=1
                for l2 in lines[i+1:i+25]:
                    if re.match(r'\s*(?:move-result|const|new-instance|iget|sget|move)[^ ]* '+reg+r',',l2): break
                    mi=re.match(r'\s*invoke-(?:virtual|interface)(?:/range)? \{'+reg+r'[,}][^\n]*\}, (L[^;]+;)->([^\s(]+)(\([^\n)]*\)\S+)',l2) or re.match(r'\s*invoke-(?:virtual|interface) \{'+reg+r'(?:, [^}]*)?\}, (L[^;]+;)->([^\s(]+)(\([^\n)]*\)\S+)',l2)
                    if mi:
                        rc,nm,ds=mi.groups()
                        if rc in classes and rc!=tg:
                            # cast target must be a subtype of the method's declared class
                            if rc not in set(chain(tg)): err('CAST_NOT_SUBTYPE|%s: check-cast %s then %s->%s'%(c,tg,rc,nm),c)
print("classes:",len(classes),"| observe sites checked:",n_obs,"| casts followed:",n_cast,"| type errors:",len(errs))
for k,w in list(errs.items())[:limit]: print(k[:230])
