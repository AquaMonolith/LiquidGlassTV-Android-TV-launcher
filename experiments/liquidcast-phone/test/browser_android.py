"""Actual Chromium HTTPS fixture -> RFC1918 Android TV endpoint. No production deployment or real media. No blanket TLS or mixed-form bypass."""
import os, contextlib, datetime, functools, http.server, pathlib, ssl, subprocess, tempfile, threading, urllib.parse, hashlib, base64
from cryptography import x509
from cryptography.x509.oid import NameOID
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives import hashes, serialization
from playwright.sync_api import sync_playwright
ROOT=pathlib.Path(__file__).resolve().parent.parent
CSP="default-src 'none'; script-src 'self'; style-src 'self'; connect-src 'none'; form-action http:; base-uri 'none'; frame-ancestors 'none'; object-src 'none'"
def cert(folder):
    key=ec.generate_private_key(ec.SECP256R1())
    subject=x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,'localhost')])
    now=datetime.datetime.now(datetime.timezone.utc)
    c=(x509.CertificateBuilder().subject_name(subject).issuer_name(subject).public_key(key.public_key())
       .serial_number(x509.random_serial_number()).not_valid_before(now-datetime.timedelta(minutes=1))
       .not_valid_after(now+datetime.timedelta(hours=1)).add_extension(x509.SubjectAlternativeName([x509.DNSName('localhost')]),critical=False)
       .sign(key,hashes.SHA256()))
    (folder/'tls.crt').write_bytes(c.public_bytes(serialization.Encoding.PEM))
    (folder/'tls.key').write_bytes(key.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption()))
    pin=base64.b64encode(hashlib.sha256(key.public_key().public_bytes(serialization.Encoding.DER,serialization.PublicFormat.SubjectPublicKeyInfo)).digest()).decode()
    return pin
class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def do_GET(self):
        self.server.seen.append((self.command,self.path,self.headers.get('Referer')))
        file={'/cast-test-v2':'index.html','/cast-test-v2/style.css':'style.css','/cast-test-v2/phone.mjs':'phone.mjs'}.get(self.path)
        if not file:self.send_error(404);return
        data=(ROOT/'web'/file).read_bytes()
        typ={'html':'text/html','css':'text/css','mjs':'text/javascript'}[file.rsplit('.',1)[1]]
        self.send_response(200);self.send_header('Content-Type',typ+'; charset=utf-8')
        self.send_header('Content-Security-Policy',CSP);self.send_header('Referrer-Policy','no-referrer');self.send_header('Cache-Control','no-store')
        self.send_header('X-Content-Type-Options','nosniff');self.send_header('Content-Length',str(len(data)));self.end_headers();self.wfile.write(data)
    def do_POST(self):
        self.server.seen.append(('POST',self.path,None));self.send_error(405)

import json,time
from pathlib import Path
APK="com.liquidglasstv.launcher"
def command(*args,timeout=30):
    return subprocess.check_output(args,stderr=subprocess.STDOUT,timeout=timeout).decode().strip()
def ready(i):
    deadline=time.monotonic()+70
    while time.monotonic()<deadline:
        try:
            raw=command('adb','shell','run-as',APK,'cat','cache/phone-ci-'+str(i))
            qr,relay=raw.splitlines();return qr,int(relay)
        except (ValueError,subprocess.SubprocessError):time.sleep(1)
    raise RuntimeError("Android QR not ready")
def run():
    with tempfile.TemporaryDirectory(prefix='lgt-phone-android-') as td:
        folder=Path(td);pin=cert(folder)
        server=http.server.ThreadingHTTPServer(('127.0.0.1',18443),Handler);server.seen=[];server.loopback=False
        ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);ctx.load_cert_chain(folder/'tls.crt',folder/'tls.key');server.socket=ctx.wrap_socket(server.socket,server_side=True)
        threading.Thread(target=server.serve_forever,daemon=True).start()
        try:
            with sync_playwright() as p:
                b=p.chromium.launch(headless=True,args=['--no-sandbox','--ignore-certificate-errors-spki-list='+pin])
                for i,name in enumerate(['fixture.png','fixture.mp4','fixture.heic','fixture.mov'],1):
                    qr,relay=ready(i);url=urllib.parse.urlsplit(qr)
                    assert url.scheme=='https' and url.netloc=='localhost:18443' and url.path=='/cast-test-v2'
                    fields=dict(urllib.parse.parse_qsl(url.fragment));host=fields['h'];port=int(fields['p'])
                    import ipaddress
                    assert ipaddress.ip_address(host) in ipaddress.ip_network('10.0.0.0/8') or ipaddress.ip_address(host) in ipaddress.ip_network('192.168.0.0/16') or ipaddress.ip_address(host) in ipaddress.ip_network('172.16.0.0/12')
                    forward=int(command('adb','forward','tcp:0','tcp:'+str(relay)))
                    # Emulated TV is isolated behind NAT. Preserve the real private URL and Host.
                    rule=['-p','tcp','-d',host,'--dport',str(port),'-j','REDIRECT','--to-ports',str(forward)]
                    command('sudo','iptables','-t','nat','-A','OUTPUT',*rule)
                    page=b.new_page(viewport={'width':390,'height':844},is_mobile=True,has_touch=True)
                    posts=[];page.on('request',lambda req:posts.append((req.method,req.url,req.post_data)) if req.method=='POST' else None)
                    stage='open'
                    local_responses=[]
                    page.on('response',lambda res:local_responses.append(res.status) if urllib.parse.urlsplit(res.url).path=='/receive' else None)
                    try:
                        page.goto(qr)
                        stage='pair'
                        page.wait_for_function("!document.querySelector('#media').disabled")
                        assert page.url=='https://localhost:18443/cast-test-v2'
                        stage='choose'
                        if name=='fixture.heic': # iOS picker may report generic/empty MIME, detect actual bytes.
                            page.locator('#media').set_input_files({'name':'test.HEIF','mimeType':'','buffer':(ROOT/'build'/name).read_bytes()})
                        elif name=='fixture.mov':
                            page.locator('#media').set_input_files({'name':'test.MOV','mimeType':'application/octet-stream','buffer':(ROOT/'build'/name).read_bytes()})
                        else:page.locator('#media').set_input_files(str(ROOT/'build'/name))
                        stage='prepare'
                        page.locator('#prepare').click();page.wait_for_function("!document.querySelector('#send').disabled")
                        stage='post'
                        assert not posts
                        page.locator('#send').click()
                        # Never suppress or bypass mixed-form or private-network prompts.
                        stage='navigate'
                        page.wait_for_url(f'http://{host}:{port}/receive',timeout=20000)
                        stage='reply'
                        assert "Проверьте телевизор" in page.locator('body').inner_text(timeout=8000)
                        stage='privacy'
                        assert len(posts)==1 and fields['k'] not in posts[0][2] and name not in posts[0][2]
                        assert not any(x[0]=='POST' for x in server.seen)
                        assert fields['k'] not in str(server.seen)
                        print("PASS Chromium mobile HTTPS -> RFC1918 encrypted POST -> Android endpoint",name,flush=True)
                    except Exception as exc:
                        print("BROWSER_TRANSFER_FAIL no security warning bypassed",name,"stage",stage,"type",type(exc).__name__,"post_count",len(posts),"local_responses",local_responses,flush=True)
                        # Avoid printing any QR URL, media bytes or form fields.
                        try:
                            print('sender_controls',page.locator('#media').count(),page.locator('#send').count(),flush=True)
                        except Exception:pass
                        raise RuntimeError("browser failed/blocked local form; no bypass") from None
                    finally:
                        page.close();command('sudo','iptables','-t','nat','-D','OUTPUT',*rule)
                        command('adb','forward','--remove','tcp:'+str(forward))
                b.close()
        finally:server.shutdown();server.server_close()
if __name__=='__main__':run()
