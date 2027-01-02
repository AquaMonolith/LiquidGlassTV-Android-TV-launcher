import hashlib, pathlib, socket, ssl, subprocess, sys, tempfile, struct
import Sender
root=pathlib.Path(__file__).resolve().parents[1]
host="127.0.0.1"
# Test-only loopback injection, production Sender and TV policy reject loopback.
Sender.RANGES=[__import__("ipaddress").ip_network("127.0.0.1/32")]
def launch(output,ms=10000):
    p=subprocess.Popen(['java','-cp',str(root/'build'),'com.liquidglasstv.localcast.Fixture',str(root/'build/fixture.p12'),host,output,str(ms)],stdout=subprocess.PIPE,text=True)
    line=p.stdout.readline().strip()
    if not line.startswith('lgtcast://'): raise RuntimeError('Fixture launch failed')
    return p,line
def end(p):
    output=p.stdout.read().strip()
    assert p.wait(timeout=15)==0
    return output
def raw_connect(uri):
    host,port,pin,token=Sender.parse(uri)
    c=ssl.SSLContext(ssl.PROTOCOL_TLS_CLIENT);c.check_hostname=False;c.verify_mode=ssl.CERT_NONE;c.minimum_version=ssl.TLSVersion.TLSv1_2
    s=c.wrap_socket(socket.create_connection((host,port),timeout=3),server_hostname=None)
    assert hashlib.sha256(s.getpeercert(binary_form=True)).digest()==pin
    return s,token
with tempfile.TemporaryDirectory(dir=root/'build') as d:
    for name,kind in [('fixture.png',2),('fixture.jpg',1),('fixture.mp4',3)]:
        path=root/'build'/name
        p,u=launch(d);Sender.send(u,path,kind)
        assert end(p)==f'OK {kind} '+hashlib.sha256(path.read_bytes()).hexdigest()
        try: Sender.send(u,path,kind);raise AssertionError('replay accepted')
        except OSError: pass
        print('PASS original',name,'byte-identical, replay rejected')
    p,u=launch(d)
    pin=Sender.parse(u)[2].hex()
    try: Sender.send(u.replace(pin,'00'*32),root/'build/fixture.png',2);raise AssertionError('wrong pin accepted')
    except ValueError as e: assert 'pin mismatch' in str(e)
    Sender.send(u,root/'build/fixture.png',2);assert end(p).startswith('OK 2 ')
    print('PASS wrong certificate pin refused before credentials; genuine sender succeeds')
    p,u=launch(d)
    with raw_connect(u)[0] as s:
        s.sendall(Sender.MAGIC+b'\x00'*32);assert s.recv(1)==b'\x00'
    Sender.send(u,root/'build/fixture.png',2);assert end(p).startswith('OK 2 ')
    print('PASS wrong token rejected; genuine sender succeeds')
    p,u=launch(d)
    s,token=raw_connect(u)
    with s:
        s.sendall(Sender.MAGIC+token);assert s.recv(1)==b'\x01'
        s.sendall(b'\x02'+struct.pack('>Q',Sender.MAX[2]+1))
    assert end(p)=='FAIL'
    print('PASS oversized authenticated payload rejected')
    p,u=launch(d)
    s,token=raw_connect(u)
    with s:
        s.sendall(Sender.MAGIC+token);assert s.recv(1)==b'\x01'
        s.sendall(b'\x02'+struct.pack('>Q',12)+b'not_png_data')
    assert end(p)=='FAIL'
    print('PASS malformed media signature rejected')
    p,u=launch(d)
    s,token=raw_connect(u)
    with s:
        s.sendall(Sender.MAGIC+token);assert s.recv(1)==b'\x01'
        payload=(root/'build/fixture.png').read_bytes()
        s.sendall(b'\x02'+struct.pack('>Q',len(payload))+payload[:20])
    assert end(p)=='FAIL'
    print('PASS truncated authenticated payload rejected, token consumed')
    p,u=launch(d,1200)
    assert end(p)=='FAIL'
    print('PASS absolute session expiry')
