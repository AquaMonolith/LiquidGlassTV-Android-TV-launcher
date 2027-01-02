"""Mobile layout verification with synthetic, unusable QR only. No real media or TV endpoint."""
import tempfile, ssl, threading, ipaddress, pathlib, base64
from playwright.sync_api import sync_playwright
from browser_android import cert, Handler
from http.server import ThreadingHTTPServer
import urllib.parse
ROOT=pathlib.Path(__file__).resolve().parent.parent
# The real design files use /cast-test-v2 references, but protocol v1 is still accepted
# on this design-only branch; the fake connection is never sent anywhere.
class V2Handler(Handler):
    def do_GET(self):
        original=self.path
        self.path=self.path.replace('/cast-test-v2','/cast-test',1)
        try: super().do_GET()
        finally: self.path=original
def run():
    with tempfile.TemporaryDirectory() as td:
        folder=pathlib.Path(td)
        pin=cert(folder);server=ThreadingHTTPServer(('127.0.0.1',18443),V2Handler);server.seen=[]
        ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);ctx.load_cert_chain(folder/'tls.crt',folder/'tls.key');server.socket=ctx.wrap_socket(server.socket,server_side=True)
        threading.Thread(target=server.serve_forever,daemon=True).start()
        try:
            with sync_playwright() as p:
                b=p.chromium.launch(headless=True,args=['--no-sandbox','--ignore-certificate-errors-spki-list='+pin])
                for width,height in [(320,568),(390,844),(430,932),(1280,800)]:
                    page=b.new_page(viewport={'width':width,'height':height},is_mobile=width<500,has_touch=width<500,device_scale_factor=1)
                    requests=[];page.on('request',lambda r:requests.append((r.method,r.url)))
                    errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
                    page.goto('https://localhost:18443/cast-test-v2#v=1&h=192.168.254.254&p=9999&s='+'0'*32+'&k='+'0'*64)
                    page.wait_for_function("!document.querySelector('#media').disabled")
                    assert page.url=='https://localhost:18443/cast-test-v2'
                    assert page.evaluate('document.documentElement.scrollWidth <= innerWidth+1')
                    for selector in ('#media','#prepare','#send','summary'):
                        box=page.locator(selector).bounding_box()
                        assert box and box['height']>=48 and box['x']>=0 and box['x']+box['width']<=width+1
                    assert 'image/heic' in page.locator('#media').get_attribute('accept')
                    assert 'video/quicktime' in page.locator('#media').get_attribute('accept')
                    assert not page.locator('details').evaluate('(d)=>d.open')
                    page.locator('summary').click()
                    assert page.locator('details').evaluate('(d)=>d.open') and page.locator('.help-body').is_visible()
                    page.locator('summary').click()
                    assert not page.locator('details').evaluate('(d)=>d.open')
                    assert not errors and all(m=='GET' and urllib.parse.urlsplit(u).netloc=='localhost:18443' for m,u in requests)
                    if width==390: page.screenshot(path=str(ROOT/'build'/'phone-design-mobile.png'),full_page=True)
                    print('PASS responsive',width,height,flush=True)
                    page.close()
                b.close()
        finally: server.shutdown();server.server_close()
if __name__=='__main__':run()
