import base64, hashlib, http.client, pathlib, socket, subprocess, tempfile, time, urllib.parse
from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.kdf.hkdf import HKDF
from cryptography.hazmat.primitives.ciphers.aead import AESGCM
ROOT=pathlib.Path(__file__).resolve().parent.parent
SID=bytes(range(48,64));SECRET=bytes(range(64,96));ORIGIN='https://fixture.invalid'
def start(out,origin=ORIGIN,millis=12000):
    p=subprocess.Popen(['java','-cp',str(ROOT/'build'),'com.liquidglasstv.launcher.liquidcast.pc.PhoneFixture',origin,str(out),str(millis)],stdout=subprocess.PIPE,text=True)
    return p,int(p.stdout.readline().strip())
def envelope(port,data,kind,origin=ORIGIN,nonce=b'012345678901',sid=SID,key_secret=SECRET):
    key=HKDF(algorithm=hashes.SHA256(),length=32,salt=sid,info=b'LGT-BROWSER-CAST-v1').derive(key_secret)
    aad=f'LGCAST02\n{sid.hex()}\n127.0.0.1:{port}\n{origin}'.encode()
    enc=AESGCM(key).encrypt(nonce,bytes([kind])+data,aad)
    b64=lambda x:base64.urlsafe_b64encode(x).rstrip(b'=').decode()
    return f's={sid.hex()}&n={b64(nonce)}&c={b64(enc)}'.encode()
def post(port,b,headers=None,path='/receive'):
    c=http.client.HTTPConnection('127.0.0.1',port,timeout=15)
    try:
        h={'Content-Type':'application/x-www-form-urlencoded','Origin':ORIGIN}
        h.update(headers or {})
        c.request('POST',path,body=b,headers=h)
        r=c.getresponse();answer=r.read();assert r.getheader('Cache-Control')=='no-store'
        return r.status,answer
    finally:c.close()
def finish(p,out,truth,kind=None,data=None):
    txt=p.communicate(timeout=15)[0].strip();assert p.returncode==0
    if truth: assert txt==f'RECEIVED {kind}' and out.read_bytes()==data
    else: assert txt=='REJECTED' and not out.exists()
def refused(port,b):
    try: post(port,b)
    except (OSError,http.client.HTTPException): return
    raise AssertionError('Consumed server still listening')
def run():
    with tempfile.TemporaryDirectory(prefix='lgt-phone-fixture-') as td:
        folder=pathlib.Path(td)
        cases=[('fixture.jpg',1),('fixture.png',2),('fixture.mp4',3),('fixture.heic',4),('fixture.mov',5)]
        for filename,kind in cases:
            data=(ROOT/'build'/filename).read_bytes(); out=folder/filename
            p,port=start(out)
            body=envelope(port,data,kind)
            assert SECRET.hex().encode() not in body and data[:30] not in body
            assert post(port,body,{'Origin':'null'})[0]==200
            finish(p,out,True,kind,data);refused(port,body)
            print(f'{filename}: exact bytes + one-use PASS')
        data=(ROOT/'build'/'fixture.jpg').read_bytes();out=folder/'tamper.jpg'
        p,port=start(out)
        body=envelope(port,data,1)
        tampered=bytearray(body);tampered[-8]=ord('A') if tampered[-8]!=ord('A') else ord('B')
        assert post(port,bytes(tampered))[0]==400 and not out.exists()
        assert post(port,envelope(port,data,1,key_secret=bytes(32)))[0]==400 and not out.exists()
        assert post(port,envelope(port,data,1,origin='https://wrong.invalid'))[0]==400 and not out.exists()
        assert post(port,body)[0]==200;finish(p,out,True,1,data)
        print('ciphertext tamper / wrong QR secret / AAD origin mismatch / valid recovery PASS')
        out=folder/'header.jpg';p,port=start(out);body=envelope(port,data,1)
        assert post(port,body,{'Host':'public.invalid'})[0]==400
        assert post(port,body,{'Origin':'https://wrong.invalid'})[0]==400
        assert post(port,body,path='/receive?foo=bar')[0]==400
        assert post(port,body)[0]==200;finish(p,out,True,1,data)
        print('Host/origin/target validation PASS')
        out=folder/'type.jpg';p,port=start(out);body=envelope(port,b'notmedia'*10,1)
        assert post(port,body)[0]==400;finish(p,out,False);refused(port,body)
        print('authenticated malformed media consumes one-use token PASS')
        # A valid encrypted envelope cannot relabel a still as MP4/MOV, a movie as HEIC,
        # or pass a malformed/truncated ISO-BMFF container based on an ftyp signature alone.
        heic=(ROOT/'build'/'fixture.heic').read_bytes();mov=(ROOT/'build'/'fixture.mov').read_bytes()
        malformed=[
          ('heif-as-mp4',heic,3),('mov-as-mp4',mov,3),('mov-as-heif',mov,4),
          ('ftyp-only',b'\\x00\\x00\\x00\\x14ftypheic\\x00\\x00\\x00\\x00mif1',4),
          ('truncated-heif',heic[:-1],4),('truncated-mov',mov[:-1],5),
          ('avif-brand',heic[:8]+b'avif'+heic[12:],4),
          ('bad-extended-length',b'\\x00\\x00\\x00\\x01ftyp\\x00\\x00\\x00\\x01\\x00\\x00\\x00\\x00'+heic[8:],4),
          ('image-cap',heic+b'\\x00'*(4*1024*1024+1-len(heic)),4)]
        for label,payload,kind in malformed:
            out=folder/label;p,port=start(out,millis=30000 if label=='image-cap' else 12000);body=envelope(port,payload,kind)
            if label=='image-cap':
                # A server returning a hard rejection may close while a local large POST is still being flushed.
                # Require prompt process exit and no accepted media, never count a timeout or transport failure as success.
                try:
                    code,_=post(port,body);assert code==400
                except (BrokenPipeError,ConnectionResetError):
                    p.wait(timeout=4)
                finish(p,out,False);refused(port,body)
            else:
                assert post(port,body)[0]==400;finish(p,out,False);refused(port,body)
            print(label+' rejected + one-use consumed PASS')
        out=folder/'expired.jpg';p,port=start(out,millis=750);finish(p,out,False)
        refused(port,envelope(port,data,1));print('absolute session expiration PASS')
        out=folder/'cap.jpg';p,port=start(out)
        with socket.create_connection(('127.0.0.1',port),timeout=2) as s:
            s.sendall(f'POST /receive HTTP/1.1\r\nHost: 127.0.0.1:{port}\r\nContent-Type: application/x-www-form-urlencoded\r\nContent-Length: 99999999\r\n\r\n'.encode())
            assert s.recv(100).startswith(b'HTTP/1.1 400')
        assert post(port,envelope(port,data,1))[0]==200;finish(p,out,True,1,data)
        print('length cap / valid recovery PASS')
        out=folder/'drip.jpg';p,port=start(out,millis=1100)
        with socket.create_connection(('127.0.0.1',port),timeout=1) as s:
            s.sendall(b'POST /receive HTTP/1.1\r\nHost: ')
            time.sleep(1.25)
            assert s.recv(16)==b'' # watchdog closes despite incomplete header
        finish(p,out,False);print('stalled peer bounded by absolute watchdog PASS')
if __name__=='__main__':run()
