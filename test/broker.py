#!/usr/bin/env python3
"""Minimal MQTT 3.1.1 test broker (QoS0, retain, will, wildcard subscribe, ping). Test use only."""
import asyncio, sys, time, json

class Conn:
    def __init__(s, r, w): s.r=r; s.w=w; s.cid=None; s.will=None; s.subs=[]; s.clean=False
def match(filt, topic):
    f=filt.split('/'); t=topic.split('/')
    for i,x in enumerate(f):
        if x=='#': return True
        if i>=len(t): return False
        if x!='+' and x!=t[i]: return False
    return len(f)==len(t)
def enc_len(n):
    out=bytearray()
    while True:
        d=n%128; n//=128
        if n: d|=0x80
        out.append(d)
        if not n: break
    return bytes(out)
def pkt(h, body): return bytes([h])+enc_len(len(body))+body
def s2b(s): b=s.encode(); return len(b).to_bytes(2,'big')+b

class Broker:
    def __init__(s, log): s.conns=[]; s.retained={}; s.log=log; s.pings=0; s.users={'ha':'secret'}; s.require_auth=False; s.accepting=True; s.msgs=[]
    def deliver(s, topic, payload, retain, origin=None):
        s.msgs.append((topic,payload,retain))
        if retain:
            if payload: s.retained[topic]=payload
            else: s.retained.pop(topic,None)
        for c in list(s.conns):
            if c is origin: continue
            if any(match(f,topic) for f in c.subs):
                try: c.w.write(pkt(0x30|(1 if False else 0), s2b(topic)+payload))
                except Exception: pass
    async def handle(s, r, w):
        c=Conn(r,w); graceful=False
        if not s.accepting: w.close(); return
        try:
            while True:
                h=await r.readexactly(1); mult=1; ln=0
                while True:
                    d=(await r.readexactly(1))[0]; ln+=(d&0x7f)*mult; mult*=128
                    if not d&0x80: break
                body=await r.readexactly(ln) if ln else b''
                t=h[0]&0xf0
                if t==0x10:
                    i=2+int.from_bytes(body[0:2],'big'); lvl=body[i]; fl=body[i+1]; ka=int.from_bytes(body[i+2:i+4],'big'); p=i+4
                    def rd():
                        nonlocal p
                        n=int.from_bytes(body[p:p+2],'big'); v=body[p+2:p+2+n]; p+=2+n; return v
                    c.cid=rd().decode(); c.ka=ka
                    if fl&4: wt=rd().decode(); wp=rd(); c.will=(wt,wp,bool(fl&0x20))
                    user=rd().decode() if fl&0x80 else None; pw=rd().decode() if fl&0x40 else None
                    if s.require_auth and s.users.get(user)!=pw:
                        w.write(pkt(0x20,bytes([0,4]))); await w.drain(); w.close(); return
                    s.conns.append(c); w.write(pkt(0x20,bytes([0,0]))); self_log=s.log(f"CONNECT {c.cid} ka={ka} will={c.will and c.will[0]} user={user}")
                elif t==0x30:
                    n=int.from_bytes(body[0:2],'big'); topic=body[2:2+n].decode(); payload=body[2+n:]
                    s.log(f"PUBLISH {topic} {payload[:60]!r} retain={h[0]&1}")
                    if topic=='t/ctl/kill': w.transport.abort(); return
                    s.deliver(topic,payload,bool(h[0]&1),c)
                elif t==0x80:
                    pid=body[0:2]; p=2; codes=bytearray()
                    while p<len(body):
                        n=int.from_bytes(body[p:p+2],'big'); f=body[p+2:p+2+n].decode(); p+=3+n; c.subs.append(f); codes.append(0)
                        s.log(f"SUBSCRIBE {f}")
                    w.write(pkt(0x90,pid+bytes(codes)))
                    for f in c.subs:
                        for tp,pl in list(s.retained.items()):
                            if match(f,tp): w.write(pkt(0x31,s2b(tp)+pl))
                    if any(match(f,'t/cmd/x') for f in c.subs):
                        w.write(pkt(0x30,s2b('t/cmd/x')+b'ON')); w.write(pkt(0x31,s2b('t/cmd/r')+b'OLD'))
                elif t==0xC0:
                    s.pings+=1; s.log("PINGREQ"); w.write(pkt(0xD0,b''))
                elif t==0xE0:
                    graceful=True; s.log("DISCONNECT"); return
        except (asyncio.IncompleteReadError, ConnectionError): pass
        finally:
            if c in s.conns: s.conns.remove(c)
            if c.will and not graceful:
                s.log(f"WILL {c.will[0]} {c.will[1]!r}"); s.deliver(c.will[0],c.will[1],c.will[2])
            try: w.close()
            except Exception: pass

async def main(port, logf):
    def log(m):
        logf.write(f"{time.time():.3f} {m}\n"); logf.flush()
    b=Broker(log)
    b.require_auth=('--auth' in sys.argv)
    srv=await asyncio.start_server(b.handle,'127.0.0.1',port)
    async with srv:
        while True:
            await asyncio.sleep(0.2)
            if open(logf.name+'.ctl').read().strip()=='stop': break
asyncio.run(main(int(sys.argv[1]), open(sys.argv[2],'w')))
