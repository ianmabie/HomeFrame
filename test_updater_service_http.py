"""Actual production Android Service/Bridge host wiring with real private HTTPS policy."""
import hashlib
import json
import os
import re
from pathlib import Path
import ssl
import subprocess
import sys
import tempfile
import threading
import unittest
from updater_gateway import BoundedHTTPServer, UpdateStore, make_handler, PACKAGE, CERT
from test_updater_network import CERTDATA

class ServicePolicyHTTPTest(unittest.TestCase):
    def test_delayed_prepared_concurrent_real_http_revoke(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp);apk=root/'fixture.apk';apk.write_bytes(b'test')
            # Publication fixture seam; never represents pinned-signature success.
            store=UpdateStore(root/'store','d'*32,'o'*32,lambda p,r:None)
            store.approve(dict(apk=str(apk),release=dict(schema=1,package=PACKAGE,certificate=CERT,version=6,size=4,sha256=hashlib.sha256(b'test').hexdigest())))
            public_certificate=root/'public-test-certificate.pem'
            public_certificate.write_text(re.search(r'-----BEGIN CERTIFICATE-----.*?-----END CERTIFICATE-----',(CERTDATA/'keycert.pem').read_text(),re.S).group(0)+'\n')
            tls=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER);tls.load_cert_chain(str(CERTDATA/'keycert.pem'))
            remote=BoundedHTTPServer(('127.0.0.1',0),make_handler(store),tls=tls)
            operator=BoundedHTTPServer(('127.0.0.1',0),make_handler(store,True),workers=2)
            threads=[threading.Thread(target=s.serve_forever,daemon=True) for s in (remote,operator)]
            for t in threads:t.start()
            try:
                command=[sys.executable,'-B','tests/run_updater_lifecycle_tests.py','--work-dir',str(root/'java'),'--case','gateway','--endpoint','https://localhost:'+str(remote.server_port),'--operator','http://127.0.0.1:'+str(operator.server_port),'--certificate',str(public_certificate)]
                result=subprocess.run(command,capture_output=True,text=True,timeout=45,env=dict(os.environ,PYTHONDONTWRITEBYTECODE='1'))
                self.assertEqual(result.returncode,0,result.stdout+result.stderr)
                self.assertIn('gateway: 4 assertions',result.stdout)
                self.assertIsNone(json.loads(store.index.read_text())['release'])
                self.assertIsNone(store.state['release'])
            finally:
                for s in (remote,operator):s.shutdown();s.server_close()
                for t in threads:t.join()
                store.close()

if __name__=='__main__':unittest.main()
