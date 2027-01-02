"""Actual Chromium HTTPS fixture -> local HTTP form -> Java receiver; test-only localhost allow.
No production site deployment or real media. No blanket TLS certificate bypass."""
import os, contextlib, datetime, functools, http.server, pathlib, ssl, subprocess, tempfile, threading, urllib.parse, hashlib, base64
from cryptography import x509
from cryptography.x509.oid import NameOID
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.hazmat.primitives import hashes, serialization
from playwright.sync_api import sync_playwright
from phone_check import ROOT, SID, SECRET, start, finish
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
        file={'/cast-test':'index.html','/cast-test/style.css':'style.css','/cast-test/phone.mjs':'phone.mjs'}.get(self.path)
        if not file:self.send_error(404);return
        data=(ROOT/'web'/file).read_bytes()
        if file=='phone.mjs' and self.server.loopback:
            # Exactly one explicit test-only change, not in packaged source nor release.
            old=b'function privateHost(h) {'
            assert data.count(old)==1
            data=data.replace(old,old+b'\n  if(h==="127.0.0.1")return true;')
        typ={'html':'text/html','css':'text/css','mjs':'text/javascript'}[file.rsplit('.',1)[1]]
        self.send_response(200);self.send_header('Content-Type',typ+'; charset=utf-8')
        self.send_header('Content-Security-Policy',CSP);self.send_header('Referrer-Policy','no-referrer');self.send_header('Cache-Control','no-store')
        self.send_header('X-Content-Type-Options','nosniff');self.send_header('Content-Length',str(len(data)));self.end_headers();self.wfile.write(data)
    def do_POST(self):
        self.server.seen.append(('POST',self.path,None));self.send_error(405)
def run():
    with tempfile.TemporaryDirectory(prefix='lgt-web-fixture-') as d:
        d=pathlib.Path(d);pin=cert(d)
        server=http.server.ThreadingHTTPServer(('127.0.0.1',0),Handler);server.seen=[];server.loopback=False
        ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);ctx.load_cert_chain(d/'tls.crt',d/'tls.key');server.socket=ctx.wrap_socket(server.socket,server_side=True)
        thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
        origin=f'https://localhost:{server.server_port}';url=origin+'/cast-test'
        def qr(host,port):return f'{url}#v=1&h={host}&p={port}&s={SID.hex()}&k={SECRET.hex()}'
        try:
            with sync_playwright() as p:
                b=p.chromium.launch(executable_path=os.environ.get('CHROMIUM_BIN','/usr/bin/chromium'),headless=True,args=['--no-sandbox','--disable-gpu','--disable-software-rasterizer','--no-zygote','--ignore-certificate-errors-spki-list='+pin])
                for w in [320,390]:
                    page=b.new_page(viewport={'width':w,'height':844},is_mobile=True,has_touch=True)
                    for h in ['8.8.8.8','127.0.0.1','192.168.01.1']:
                        page.goto(qr(h,49152));page.wait_for_function("document.querySelector('#status').textContent.startsWith('Откройте')")
                        page.wait_for_function('!location.hash');assert page.url==url and page.locator('#media').is_disabled()
                    page.goto(qr('192.168.1.123',49152));page.wait_for_function("!document.querySelector('#media').disabled")
                    assert page.url==url and page.evaluate('document.documentElement.scrollWidth <= innerWidth')
                    assert page.locator('#send').is_disabled()
                    page.close()
                print('production private-IP validation and 320/390px mobile layout PASS')
                server.loopback=True
                for filename,kind in [('fixture.jpg',1),('fixture.png',2),('fixture.mp4',3)]:
                    out=d/filename
                    fixture,port=start(out,origin=origin,millis=30000)
                    page=b.new_page(viewport={'width':390,'height':844},is_mobile=True,has_touch=True)
                    requests=[]
                    page.on('request',lambda req:requests.append((req.method,req.url,req.post_data)))
                    try:
                        page.goto(qr('127.0.0.1',port));page.wait_for_function("!document.querySelector('#media').disabled")
                        assert page.url==url
                        page.locator('#media').set_input_files(str(ROOT/'build'/filename))
                        page.locator('#prepare').click();page.wait_for_function("!document.querySelector('#send').disabled")
                        assert page.locator('#media').input_value()==''
                        assert not any(r[0]=='POST' for r in requests)
                        page.locator('#send').click()
                        page.wait_for_url(f'http://127.0.0.1:{port}/receive',timeout=15000)
                        assert 'Проверьте телевизор' in page.locator('body').inner_text()
                        finish(fixture,out,True,kind,(ROOT/'build'/filename).read_bytes())
                        posts=[r for r in requests if r[0]=='POST'];assert len(posts)==1 and posts[0][1].endswith('/receive')
                        assert SECRET.hex() not in posts[0][2] and filename not in posts[0][2]
                        assert SECRET.hex() not in str(server.seen)
                        assert not any(r[0]=='POST' for r in server.seen)
                        print(f'Chromium HTTPS -> encrypted local form -> Java {filename}: byte match PASS')
                    finally:
                        if fixture.poll() is None:fixture.terminate();fixture.wait(timeout=3)
                        page.close()
                b.close()
        finally:server.shutdown();server.server_close()
if __name__=='__main__':run()
