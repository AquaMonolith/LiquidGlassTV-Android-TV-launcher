"""Local Cast test client: QR is supplied through hidden prompt, never as a command argument."""
import binascii, getpass, hashlib, hmac, ipaddress, pathlib, socket, ssl, struct, sys, urllib.parse
MAGIC=b'LGCAST01'
RANGES=[ipaddress.ip_network(x) for x in ['10.0.0.0/8','172.16.0.0/12','192.168.0.0/16']]
MAX={1:8*1024*1024,2:8*1024*1024,3:32*1024*1024}
def parse(uri):
    p=urllib.parse.urlsplit(uri)
    q=urllib.parse.parse_qs(p.query,strict_parsing=True)
    if p.scheme!='lgtcast' or p.netloc!='pair' or p.path or p.fragment or set(q)!={'v','host','port','pin','token'} or any(len(v)!=1 for v in q.values()): raise ValueError('Invalid pair link')
    q={k:v[0] for k,v in q.items()}
    host=ipaddress.ip_address(q['host']);port=int(q['port'])
    if q['v']!='1' or not any(host in n for n in RANGES) or not 1024<=port<=65535: raise ValueError('Invalid LAN parameters')
    pin=binascii.unhexlify(q['pin']);token=binascii.unhexlify(q['token'])
    if len(pin)!=32 or len(token)!=32: raise ValueError('Invalid QR secret')
    return str(host),port,pin,token
def send(uri,file,kind):
    host,port,pin,token=parse(uri)
    path=pathlib.Path(file);size=path.stat().st_size
    if kind not in MAX or not 12<=size<=MAX[kind]: raise ValueError('Unsupported file size')
    # Trust only the certificate fingerprint obtained from the actual TV's QR.
    # No token or media is sent until this exact pin is verified.
    ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_CLIENT);ctx.check_hostname=False;ctx.verify_mode=ssl.CERT_NONE;ctx.minimum_version=ssl.TLSVersion.TLSv1_2
    with socket.create_connection((host,port),timeout=5) as raw,ctx.wrap_socket(raw,server_hostname=None) as conn:
        if not hmac.compare_digest(hashlib.sha256(conn.getpeercert(binary_form=True)).digest(),pin):
            raise ValueError('Certificate pin mismatch; no media/token sent')
        conn.sendall(MAGIC+token)
        if conn.recv(1)!=b'\x01': raise ValueError('TV refused pairing')
        conn.sendall(bytes([kind])+struct.pack('>Q',size))
        with path.open('rb') as f:
            while (chunk:=f.read(32768)): conn.sendall(chunk)
        if conn.recv(1)!=b'\x02': raise ValueError('TV did not accept the complete file')
if __name__=='__main__':
    if len(sys.argv)!=2: sys.exit('Usage: python3 Sender.py FILE.jpg|FILE.png|FILE.mp4')
    p=pathlib.Path(sys.argv[1])
    kinds={'.jpg':1,'.jpeg':1,'.png':2,'.mp4':3}
    if p.suffix.lower() not in kinds: sys.exit('Unsupported media file')
    send(getpass.getpass('Pair URI shown on TV (keep private): '),p,kinds[p.suffix.lower()])
    print('File accepted by Local Cast receiver; rendering is separate')
