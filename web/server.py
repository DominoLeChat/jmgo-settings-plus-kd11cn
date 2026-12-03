#!/usr/bin/env python3
"""Local web page for install.sh (English). Binds to 127.0.0.1 only. No data leaves your machine.
Run: python3 web/server.py [--port 8080] [--bind 127.0.0.1]   (Docker: see docker-compose.yml)"""
import http.server,subprocess,urllib.parse,os,sys,re,argparse
ROOT=os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
IPRE=re.compile(r'^[A-Za-z0-9.\-]{1,253}$')
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(s):
        u=urllib.parse.urlparse(s.path); q=urllib.parse.parse_qs(u.query)
        if u.path=='/':
            s.send_response(200); s.send_header('Content-Type','text/html; charset=utf-8'); s.end_headers(); s.wfile.write(open(ROOT+'/web/index.html','rb').read()); return
        if u.path=='/run':
            ip=q.get('ip',[''])[0]; port=q.get('port',['5555'])[0]; mod=q.get('mod',[''])[0]; dry=q.get('dry',['1'])[0]=='1'
            if not IPRE.match(ip) or not port.isdigit() or (mod and not re.match(r'^[\w./\-]+$',mod)): s.send_error(400,'bad parameter'); return
            cmd=[ROOT+'/install.sh',ip,port]+(['--dry-run'] if dry else [])+(['--mod',mod] if mod else [])
            s.send_response(200); s.send_header('Content-Type','text/plain; charset=utf-8'); s.end_headers()
            # stdin is closed: the typed UNINSTALL confirmation can only be given in a terminal, never from this page
            p=subprocess.Popen(cmd,stdin=subprocess.DEVNULL,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,cwd=ROOT)
            for line in p.stdout: s.wfile.write(line); s.wfile.flush()
            s.wfile.write(f'\n[exit code {p.wait()}]\n'.encode()); return
        s.send_error(404)
    def log_message(s,*a): pass
def jdk17_check():
    """JDK 17 is required (README 'Why JDK 17'). Same check as the shell scripts; no fallback to another version."""
    r=subprocess.run(['bash','-c','. "$1/tools/jdk17.sh" && JDK17_QUIET=1 pin_jdk17 && echo "$JAVA_HOME"','_',ROOT],capture_output=True,text=True)
    return r.returncode==0,(r.stdout.strip() if r.returncode==0 else r.stderr.strip())
if __name__=='__main__':
    ok,msg=jdk17_check()
    if not ok: sys.exit('Cannot start: '+msg)
    print('JDK 17:',msg)
    a=argparse.ArgumentParser(); a.add_argument('--port',type=int,default=8080); a.add_argument('--bind',default='127.0.0.1'); a=a.parse_args()
    print(f'Open http://{a.bind}:{a.port}/'); http.server.ThreadingHTTPServer((a.bind,a.port),H).serve_forever()
