# Audit: every packed/sparse switch keyed on 0x7f resource ids must map the same view NAMES to the same targets as the official app.
import re,os,sys
def pub(r):
    n2i={};i2n={}
    for m in re.finditer(r'<public type="id" name="([^"]+)" id="(0x7f[0-9a-f]+)"',open(r+'/res/values/public.xml').read()):
        n2i[m.group(1)]=int(m.group(2),16); i2n[int(m.group(2),16)]=m.group(1)
    return n2i,i2n
def walk(r):
    for s in sorted(os.listdir(r)):
        if s.startswith('smali'):
            for dp,_,fs in os.walk(f'{r}/{s}'):
                for f in fs:
                    if f.endswith('.smali'): yield os.path.join(dp,f)[len(r)+len(s)+2:],os.path.join(dp,f)
def tables(path,i2n):
    t=open(path,errors='ignore').read(); out=[]
    for m in re.finditer(r'\.(packed|sparse)-switch ?(0x[0-9a-f]+)?\n(.*?)\.end (?:packed|sparse)-switch',t,re.S):
        kind=m.group(1); lines=[l.strip() for l in m.group(3).split('\n') if l.strip()]
        d={};ok=True
        if kind=='packed':
            base=int(m.group(2),16)
            if (base>>24)!=0x7f: continue
            for i,tg in enumerate(lines): d[i2n.get(base+i,'?%x'%(base+i))]=tg
        else:
            ents=[l.split(' -> ') for l in lines]
            keys=[int(k,16) for k,_ in ents]
            if not keys or (keys[0]>>24)!=0x7f: continue
            ok=keys==sorted(keys)
            for k,tg in ents: d[i2n.get(int(k,16),'?'+k)]=tg
        out.append((kind,d,ok))
    return out
K,REF=sys.argv[1],sys.argv[2]
kn,ki=pub(K); rn,ri=pub(REF)
ref={rel:p for rel,p in walk(REF)}
tot=bad=info=0
for rel,p in walk(K):
    tk=tables(p,ki)
    if not tk: continue
    rt=tables(ref[rel],ri) if rel in ref else []
    for i,(kind,d,ok) in enumerate(tk):
        tot+=1; problems=[]
        if not ok: problems.append('sparse keys unsorted')
        if any(n.startswith('?') for n in d): problems.append('unknown id keys')
        if i<len(rt):
            extra=set(d)-set(rt[i][1])
            if extra: problems.append('names not in official table: %s'%sorted(extra)[:3])
            miss=set(rt[i][1])-set(d)
            if miss: info+=1
        if problems: bad+=1; print('BAD',rel,'#%d'%i,kind,problems)
print('switch tables keyed on resource ids:',tot,'| problems:',bad,'| tables with fewer entries than official (info):',info)
