import re,os,sys
root=sys.argv[1]
m=open(root+'/AndroidManifest.xml',encoding='utf-8').read()
classes=set()
for d in sorted(os.listdir(root)):
    if d.startswith('smali'):
        for dp,_,fs in os.walk(f'{root}/{d}'):
            for f in fs:
                if f.endswith('.smali'): classes.add((os.path.join(dp,f)[len(root)+len(d)+2:-6]).replace('/','.'))
pkg=re.search(r'package="([^"]+)"',m).group(1)
comps=re.findall(r'<(activity|activity-alias|service|receiver|provider)\b[^>]*?android:name="([^"]+)"',m)
miss=[];n=0
for t,nm in comps:
    n+=1
    full=nm if '.' in nm and not nm.startswith('.') else (pkg+nm if nm.startswith('.') else nm)
    if t=='activity-alias': continue
    if full.replace('$','$') not in classes: miss.append((t,full))
perms=sorted(re.findall(r'<uses-permission[^>]*android:name="([^"]+)"',m))
print('components:',n,'| classes missing:',miss)
print('permissions:',len(perms),'| dangerous/notable:',[p.split('.')[-1] for p in perms if any(k in p for k in ('INSTALL','VPN','RECORD','SYSTEM_ALERT','WRITE_SECURE','READ_LOGS','BIND_ACCESSIBILITY','MANAGE_EXTERNAL','REQUEST_INSTALL','REBOOT'))])
print('launcher activities:',re.findall(r'android:name="([^"]+)"[^>]*>(?:(?!</activity>).)*?LAUNCHER',m,re.S)[:6])
