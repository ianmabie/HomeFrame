"""Private loopback tests with CPython's preexisting public TLS test fixture.
No key generation and no successful cryptographic APK verification is simulated here.
"""
import hashlib
from http.server import ThreadingHTTPServer
import json
import os
from pathlib import Path
import socket
import ssl
import tempfile
import threading
import time
import unittest
import urllib.request
import updater_gateway as gateway

CERTDATA=Path('/opt/homebrew/Cellar/python@3.14/3.14.3_1/Frameworks/Python.framework/Versions/3.14/lib/python3.14/test/certdata')

class NetworkTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.root=Path(self.tmp.name);self.servers=[];self.peers=[]
        self.store=gateway.UpdateStore(self.root/'store','d'*32,'o'*32,lambda p,r:None)
    def tearDown(self):
        for p in self.peers:p.close()
        for s,t in self.servers:s.shutdown();s.server_close();t.join(3)
        if hasattr(self.store,'close'):self.store.close()
        self.tmp.cleanup()
    def server(self,tls=False,operator=False):
        context=None
        if tls:
            context=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
            context.load_cert_chain(str(CERTDATA/'keycert.pem'))
        cls=getattr(gateway,'BoundedHTTPServer',None)
        if cls:
            s=cls(('127.0.0.1',0),gateway.make_handler(self.store,operator),tls=context,workers=2,handshake_timeout=.5,header_timeout=.5,request_timeout=2)
        else:
            s=ThreadingHTTPServer(('127.0.0.1',0),gateway.make_handler(self.store,operator))
            if context:s.socket=context.wrap_socket(s.socket,server_side=True)
        t=threading.Thread(target=s.serve_forever,daemon=True);t.start();self.servers.append((s,t));return s
    def peer(self,s,tls=False):
        p=socket.create_connection(s.server_address,timeout=2)
        if tls:
            # Trust only this public fixture; real handshake and certificate validation.
            c=ssl.create_default_context(cafile=str(CERTDATA/'keycert.pem'))
            p=c.wrap_socket(p,server_hostname='localhost')
        self.peers.append(p);return p
    def request(self,s,tls=False,operator=False):
        p=self.peer(s,tls)
        p.sendall(('GET '+('/v1/status' if operator else '/v1/release')+' HTTP/1.0\r\nAuthorization: Bearer '+('o' if operator else 'd')*32+'\r\n\r\n').encode())
        data=b''
        while True:
            b=p.recv(65536)
            if not b:break
            data+=b
        self.assertIn(b'200 OK',data);return data
    def test_silent_tls_peer_does_not_block_legitimate_handshake(self):
        s=self.server(tls=True);silent=self.peer(s)
        try:self.request(s,tls=True)
        except (TimeoutError,socket.timeout):self.fail('unauthenticated silent peer blocked TLS accept')
        time.sleep(.7)
        self.assertEqual(silent.recv(1),b'')
    def test_real_tls_and_plain_header_absolute_timeout_and_bounded_admission(self):
        for tls in (False,True):
            s=self.server(tls=tls);p=self.peer(s,tls);p.sendall(b'GET /v1/release HTTP/1.0\r\nX: ')
            self.request(s,tls=tls)
            started=time.monotonic()
            for _ in range(5):
                try:p.sendall(b'x')
                except OSError:break
                time.sleep(.15)
            p.settimeout(.3)
            try:self.assertEqual(p.recv(1),b'')
            except ConnectionResetError:pass
            except socket.timeout:self.fail('dribbling headers defeated absolute header timeout')
            self.assertLess(time.monotonic()-started,1.5)
            peers=[self.peer(s,tls) for _ in range(2)]
            extra=self.peer(s)
            extra.settimeout(.3)
            try:self.assertEqual(extra.recv(1),b'')
            except ConnectionResetError:pass
            except socket.timeout:self.fail('worker saturation queued an unbounded connection')
            for x in peers:x.close()
            time.sleep(.7);self.request(s,tls=tls)
    def test_dribbling_request_body_expires_at_absolute_request_deadline(self):
        s=self.server(tls=True);p=self.peer(s,tls=True)
        p.sendall(b'POST /v1/ack HTTP/1.0\r\nAuthorization: Bearer '+b'd'*32+b'\r\nContent-Length: 100\r\n\r\n')
        for _ in range(12):
            try:p.sendall(b' ')
            except OSError:break
            time.sleep(.2)
        time.sleep(.2)
        self.assertEqual(s.active_count,0,'body dribbling must not retain worker')
        self.request(s,tls=True)

    def test_slow_apk_transfer_does_not_hold_revoke_lock_and_has_deadline(self):
        apk=self.root/'big.apk';apk.write_bytes(b'x'*(8*1024*1024));r=dict(schema=1,package=gateway.PACKAGE,certificate=gateway.CERT,version=5,size=apk.stat().st_size,sha256=hashlib.sha256(apk.read_bytes()).hexdigest())
        self.store.approve({'release':r,'apk':str(apk)})
        s=self.server();operator=self.server(operator=True);slow=self.peer(s);slow.setsockopt(socket.SOL_SOCKET,socket.SO_RCVBUF,1024)
        slow.sendall(('GET /v1/apk/'+r['sha256']+'.apk HTTP/1.0\r\nAuthorization: Bearer '+'d'*32+'\r\n\r\n').encode())
        self.assertIn(b'200',slow.recv(256));time.sleep(.1)
        req=urllib.request.Request('http://127.0.0.1:'+str(operator.server_port)+'/v1/revoke',data=b'{}',headers={'Authorization':'Bearer '+'o'*32})
        try:
            with urllib.request.urlopen(req,timeout=.7) as response:self.assertEqual(response.status,200)
        except socket.timeout:self.fail('slow APK held global revoke lock')
        time.sleep(2.2)
        self.assertEqual(getattr(s,'active_count',-1),0,'transfer deadline must release worker')

if __name__=='__main__':unittest.main()
