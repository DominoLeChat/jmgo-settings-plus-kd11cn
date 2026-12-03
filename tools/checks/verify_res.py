import os,re,sys
root=sys.argv[1]
ids=set(re.findall(r'id="(0x7f[0-9a-f]{6})"',open(root+'/res/values/public.xml').read()))
miss={}
n=0
for sub in sorted(d for d in os.listdir(root) if d.startswith('smali')):
    for dp,_,fs in os.walk(f'{root}/{sub}/com/jmgo'):
        for f in fs:
            if not f.endswith('.smali'): continue
            t=open(f'{dp}/{f}',errors='ignore').read()
            for m in re.finditer(r'const(?:/high16)? [vp]\d+, (0x7f[0-9a-f]{6})\b',t):
                n+=1
                if m.group(1) not in ids: miss.setdefault(m.group(1),set()).add(f[:-6])
print('resource-id constants checked:',n,'| unknown ids:',len(miss))
for k,v in sorted(miss.items())[:15]: print(' ',k,sorted(v)[:3])
