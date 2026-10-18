"""Real HTTP listeners and isolated storage; never read live config or sign APKs."""
import copy
import hashlib
from http.server import ThreadingHTTPServer
import json
import os
from pathlib import Path
import tempfile
import threading
import unittest
import urllib.error
import urllib.request
from unittest.mock import patch

from gateway import Store, make_handler as content_handler
from updater_gateway import CERT, PACKAGE, MAX_APK, UpdateStore, OfficialVerifier, make_handler, validate_release

class UpdateGatewayTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory(); self.root=Path(self.tmp.name)
        self.apk=self.root/'review.apk'; self.apk.write_bytes(b'not-a-signed-apk')
        self.release=dict(schema=1,package=PACKAGE,certificate=CERT,version=5,size=self.apk.stat().st_size,sha256=hashlib.sha256(self.apk.read_bytes()).hexdigest())
        self.verified=[]
        self.store=UpdateStore(self.root/'updates','device_'+'d'*32,'operator_'+'o'*32,lambda p,r:self.verified.append((p.read_bytes(),dict(r))))
        self.servers=[]
        self.device=self.server(make_handler(self.store)); self.operator=self.server(make_handler(self.store,True))
    def tearDown(self):
        for s,t in self.servers: s.shutdown();s.server_close();t.join()
        self.store.close()
        self.tmp.cleanup()
    def server(self,handler):
        s=ThreadingHTTPServer(('127.0.0.1',0),handler);t=threading.Thread(target=s.serve_forever,daemon=True);t.start();self.servers.append((s,t))
        return 'http://127.0.0.1:'+str(s.server_port)
    def request(self,base,path,token='',body=None):
        req=urllib.request.Request(base+path, data=None if body is None else json.dumps(body).encode(),headers={'Authorization':'Bearer '+token})
        with urllib.request.urlopen(req,timeout=3) as r: return r.read()
    def error(self,code,base,path,token='',body=None):
        with self.assertRaises(urllib.error.HTTPError) as e:self.request(base,path,token,body)
        self.assertEqual(e.exception.code,code)
    def approve(self): return self.request(self.operator,'/v1/approve',self.store.operator_token,{'release':self.release,'apk':str(self.apk)})
    def test_auth_and_listener_roles(self):
        for token in ('','read','push',self.store.operator_token):self.error(401,self.device,'/v1/release',token)
        for token in ('','read','push',self.store.device_token):self.error(401,self.operator,'/v1/status',token)
        self.error(404,self.device,'/v1/approve',self.store.device_token,{})
        self.error(404,self.operator,'/v1/release',self.store.operator_token)
        self.error(404,self.device,'/v1/status',self.store.device_token)
        self.assertEqual(json.loads(self.request(self.device,'/v1/release',self.store.device_token)),None)
    def test_public_content_cannot_publish_or_disclose_policy(self):
        d=self.root/'content';d.mkdir();(d/'config.json').write_text(json.dumps(dict(read_token='read',push_token='push',public_push=True,public_push_networks=['127.0.0.0/8'])))
        url=self.server(content_handler(Store(d)))
        self.request(url,'/push',body={'id':'normal','title':'LAN push remains ordinary'})
        for path in ('/v1/release','/v1/status','/v1/apk/'+self.release['sha256']+'.apk'):
            self.error(401,url,path)
            self.error(404,url,path,'read')
        self.error(404,url,'/v1/approve',body={'release':self.release,'apk':str(self.apk)})
        self.assertIsNone(self.store.state['release'])
    def test_atomic_publication_restart_ack_and_manual_recovery_retention(self):
        self.approve();self.assertEqual(len(self.verified),1)
        self.assertEqual(json.loads(self.request(self.device,'/v1/release',self.store.device_token)),self.release)
        self.assertEqual(self.request(self.device,'/v1/apk/'+self.release['sha256']+'.apk',self.store.device_token),self.apk.read_bytes())
        self.store.close()
        store=UpdateStore(self.store.directory,self.store.device_token,self.store.operator_token,self.store.verifier)
        self.assertEqual(store.state,self.store.state)
        self.store=store
        self.device=self.server(make_handler(self.store)); self.operator=self.server(make_handler(self.store,True))
        ack=dict(sha256=self.release['sha256'],version=5,phase='healthy')
        self.error(400,self.device,'/v1/ack',self.store.device_token,ack)
        for phase in ('downloaded','installed','healthy'):
            ack['phase']=phase;self.request(self.device,'/v1/ack',self.store.device_token,ack)
        self.assertEqual(self.store.state['acks'][ack['sha256']],['downloaded','installed','healthy'])
        old=dict(self.release); self.release['version']=6; self.approve()
        self.assertEqual(self.store.state['previous'],old)
        self.request(self.operator,'/v1/revoke',self.store.operator_token,{})
        self.assertIsNone(self.store.state['release']);self.assertTrue((self.store.directory/(old['sha256']+'.apk')).exists())
        self.error(404,self.device,'/v1/apk/'+old['sha256']+'.apk',self.store.device_token)
        self.error(400,self.operator,'/v1/approve',self.store.operator_token,{'release':self.release,'apk':str(self.apk)})
    def test_adversarial_manifest_and_failed_verifier_preserve_index(self):
        self.approve(); before=self.store.index.read_bytes()
        mutations=[{'version':4},{'version':True},{'version':'6'},{'package':'evil.app'},{'certificate':'0'*64},{'sha256':'../evil'},{'sha256':'0'*64},{'size':0},{'size':MAX_APK+1},{'size':True},{'schema':2},{'extra':'command'},{'url':'http://evil'}]
        for change in mutations:
            r=dict(self.release,version=6);r.update(change)
            self.error(400,self.operator,'/v1/approve',self.store.operator_token,{'release':r,'apk':str(self.apk)})
            self.assertEqual(self.store.index.read_bytes(),before)
        with patch.object(self.store,'verifier',side_effect=ValueError('unsigned')):
            r=dict(self.release,version=6)
            self.error(400,self.operator,'/v1/approve',self.store.operator_token,{'release':r,'apk':str(self.apk)})
        self.assertEqual(self.store.index.read_bytes(),before)
        self.assertFalse((self.store.directory/'incoming.part').exists())
    def test_no_path_query_redirect_or_extra_command_surface(self):
        self.approve()
        for path in ('/v1/apk/../index.json','/v1/apk/%2e%2e/index.json','/v1/apk/'+self.release['sha256']+'.apk?x=1','/v1/release?x=1','/cmd','/v1/status','/index.json'):
            self.error(404,self.device,path,self.store.device_token)
        self.error(404,self.operator,'/v1/exec',self.store.operator_token,{'command':'id'})
    def test_loopback_uses_socket_peer_not_forwarded_header(self):
        class Remote:
            client_address=('192.168.1.2',1)
            headers={'Authorization':'Bearer '+self.store.operator_token,'X-Forwarded-For':'127.0.0.1'}
            def answer(self,status,value):self.status=status
        remote=Remote();self.assertFalse(make_handler(self.store,True).auth(remote));self.assertEqual(remote.status,403)
    def test_no_credentials_empty_equal_or_content_fallback(self):
        for a,b in [('',self.store.operator_token),('same'*10,'same'*10),('a'*32,'b'*31),('a\n'*32,'b'*32)]:
            with self.assertRaises(ValueError):UpdateStore(self.root/'invalid',a,b,lambda *args:None)
    def test_partial_or_size_mismatch_never_published(self):
        r=dict(self.release,size=self.release['size']+1)
        self.error(400,self.operator,'/v1/approve',self.store.operator_token,{'release':r,'apk':str(self.apk)})
        self.assertIsNone(self.store.state['release']);self.assertIsNone(json.loads(self.store.index.read_text())['release'])
    def test_request_size_transfer_encoding_and_symlink_rejected(self):
        for headers in ({'Content-Length':'4097'},{'Transfer-Encoding':'chunked'}):
            req=urllib.request.Request(self.operator+'/v1/approve',data=b'{}',headers=dict(headers,Authorization='Bearer '+self.store.operator_token))
            with self.assertRaises(urllib.error.HTTPError) as e:urllib.request.urlopen(req,timeout=3)
            self.assertEqual(e.exception.code,413)
        link=self.root/'link.apk';link.symlink_to(self.apk)
        self.error(400,self.operator,'/v1/approve',self.store.operator_token,{'release':self.release,'apk':str(link)})
        self.assertIsNone(self.store.state['release'])
    def test_ambiguous_index_rename_reads_disk_before_next_approval(self):
        from updater_gateway import atomic_json
        self.approve();self.release['version']=6
        def renamed_then_failed(path,state):atomic_json(path,state);raise OSError('directory sync uncertain')
        with patch('updater_gateway.atomic_json',side_effect=renamed_then_failed):
            self.error(503,self.operator,'/v1/approve',self.store.operator_token,{'release':self.release,'apk':str(self.apk)})
        self.assertEqual(self.store.state['highwater'],6)
        self.assertEqual(json.loads(self.store.index.read_text())['highwater'],6)
        self.error(400,self.operator,'/v1/approve',self.store.operator_token,{'release':self.release,'apk':str(self.apk)})
    def test_revoke_rename_fsync_failure_never_serves_or_resurrects(self):
        from updater_gateway import atomic_json
        self.approve()
        def renamed_then_failed(path,state):
            atomic_json(path,state)
            raise OSError('directory fsync failed after rename')
        with patch('updater_gateway.atomic_json',side_effect=renamed_then_failed):
            self.error(503,self.operator,'/v1/revoke',self.store.operator_token,{})
        self.assertIsNone(json.loads(self.store.index.read_text())['release'])
        self.assertIsNone(self.store.state['release'])
        self.assertIsNone(json.loads(self.request(self.device,'/v1/release',self.store.device_token)))
        self.error(400,self.device,'/v1/ack',self.store.device_token,dict(sha256=self.release['sha256'],version=5,phase='installed'))
        self.assertIsNone(json.loads(self.store.index.read_text())['release'])

    def test_ack_ambiguous_failure_and_unreadable_policy_fail_closed(self):
        from updater_gateway import atomic_json
        self.approve()
        def renamed_then_failed(path,state):
            atomic_json(path,state)
            raise OSError('post rename')
        with patch('updater_gateway.atomic_json',side_effect=renamed_then_failed):
            self.error(503,self.device,'/v1/ack',self.store.device_token,dict(sha256=self.release['sha256'],version=5,phase='installed'))
        self.assertEqual(self.store.state,json.loads(self.store.index.read_text()))
        self.store.index.write_text('broken')
        self.error(503,self.device,'/v1/release',self.store.device_token)
        self.error(503,self.device,'/v1/ack',self.store.device_token,dict(sha256=self.release['sha256'],version=5,phase='installed'))

    def test_lifetime_owner_overlap_process_and_restart(self):
        import subprocess,sys
        program="""from updater_gateway import UpdateStore
import sys
try:
 s=UpdateStore(sys.argv[1],'device_'+'d'*32,'operator_'+'o'*32,lambda p,r:None)
except OSError:
 print('REFUSED');sys.exit(0)
print('ACCEPTED');sys.exit(1)
"""
        result=subprocess.run([sys.executable,'-B','-c',program,str(self.store.directory)],capture_output=True,text=True)
        self.assertEqual(result.stdout.strip(),'REFUSED',result.stderr)
        self.release['version']=6;self.approve()
        self.store.close()
        restarted=subprocess.run([sys.executable,'-B','-c',program.replace("print('ACCEPTED');sys.exit(1)","print(s.state['highwater']);s.close();sys.exit(0)"),str(self.store.directory)],capture_output=True,text=True)
        self.assertEqual(restarted.stdout.strip(),'6',restarted.stderr)
        reopened=UpdateStore(self.store.directory,self.store.device_token,self.store.operator_token,self.store.verifier)
        try:
            self.assertEqual(reopened.state['highwater'],6)
            with self.assertRaises(ValueError):reopened.approve({'release':dict(self.release,version=5),'apk':str(self.apk)})
        finally:reopened.close()

    def test_private_directory_and_symlink_descriptors(self):
        unsafe=self.root/'unsafe';unsafe.mkdir();unsafe.chmod(0o777)
        with self.assertRaises((OSError,ValueError)):UpdateStore(unsafe,self.store.device_token,self.store.operator_token,self.store.verifier)
        link=self.root/'link';link.symlink_to(self.store.directory,target_is_directory=True)
        with self.assertRaises((OSError,ValueError)):UpdateStore(link,self.store.device_token,self.store.operator_token,self.store.verifier)
        for name in ('index.tmp','incoming.part','owner.lock'):
            d=self.root/('symlink-'+name);d.mkdir(mode=0o700);(d/name).symlink_to(self.apk)
            with self.assertRaises((OSError,ValueError)):UpdateStore(d,self.store.device_token,self.store.operator_token,self.store.verifier)
        self.assertEqual(self.apk.read_bytes(),b'not-a-signed-apk')

    def test_real_directory_fsync_failure_holds_all_routes_until_reconciled(self):
        import stat
        self.approve()
        fsync=os.fsync; directory_calls=0
        def fail_directory(fd):
            nonlocal directory_calls
            if stat.S_ISDIR(os.fstat(fd).st_mode):
                directory_calls+=1
                if directory_calls>=2:raise OSError('directory fsync unavailable')
            fsync(fd)
        with patch('updater_gateway.os.fsync',side_effect=fail_directory):
            self.error(503,self.operator,'/v1/revoke',self.store.operator_token,{})
            self.assertIsNone(json.loads(self.store.index.read_text())['release'])
            self.assertIsNone(self.store.state)
            self.error(503,self.device,'/v1/release',self.store.device_token)
            self.error(503,self.device,'/v1/ack',self.store.device_token,dict(sha256=self.release['sha256'],version=5,phase='installed'))
            self.error(503,self.operator,'/v1/approve',self.store.operator_token,dict(release=dict(self.release,version=6),apk=str(self.apk)))
        self.assertIsNone(json.loads(self.request(self.device,'/v1/release',self.store.device_token)))
        self.error(400,self.device,'/v1/ack',self.store.device_token,dict(sha256=self.release['sha256'],version=5,phase='installed'))

    def test_opened_descriptor_checked_before_truncation_and_private_config(self):
        from updater_gateway import secure_open,private_json
        public=self.root/'not-private';public.write_bytes(b'preserve');public.chmod(0o644)
        with self.assertRaises(OSError):secure_open(public,os.O_WRONLY|os.O_TRUNC)
        self.assertEqual(public.read_bytes(),b'preserve')
        alias=self.root/'config-link';alias.symlink_to(public)
        with self.assertRaises(OSError):private_json(alias)
        hard=self.root/'config-hardlink';os.link(public,hard);public.chmod(0o600)
        with self.assertRaises(OSError):private_json(hard)

    def test_no_space_prevents_publication(self):
        from collections import namedtuple
        with patch('updater_gateway.shutil.disk_usage',return_value=namedtuple('Space','free')(0)):
            self.error(400,self.operator,'/v1/approve',self.store.operator_token,{'release':self.release,'apk':str(self.apk)})
        self.assertIsNone(self.store.state['release'])
    def test_resource_and_atomic_failure_do_not_advance_index(self):
        self.approve();before=self.store.index.read_bytes();r=dict(self.release,version=6)
        with patch('updater_gateway.atomic_json',side_effect=OSError('disk full')):
            self.error(503,self.operator,'/v1/approve',self.store.operator_token,{'release':r,'apk':str(self.apk)})
        self.assertEqual(self.store.index.read_bytes(),before);self.assertEqual(self.store.state['highwater'],5)
        self.assertFalse((self.store.directory/'incoming.part').exists())

class OfficialToolsTest(unittest.TestCase):
    def test_unsigned_real_apk_is_not_approvable(self):
        path=os.environ.get('FRAME_UPDATER_REVIEW_APK')
        if not path:self.skipTest('set FRAME_UPDATER_REVIEW_APK after unsigned build')
        apk=Path(path);r=dict(schema=1,package=PACKAGE,certificate=CERT,version=5,size=apk.stat().st_size,sha256=hashlib.sha256(apk.read_bytes()).hexdigest())
        sdk = next((Path(os.environ[key]).expanduser() for key in
                    ('FRAME_SDK_ROOT', 'ANDROID_SDK_ROOT', 'ANDROID_HOME') if os.environ.get(key)), None)
        if sdk is None:
            sdk = next((home for home in (Path.home()/'Library/Android/sdk', Path.home()/'Android/Sdk')
                        if (home/'build-tools/35.0.1/apksigner').is_file()), None)
        self.assertIsNotNone(sdk, 'Set FRAME_SDK_ROOT/ANDROID_SDK_ROOT/ANDROID_HOME to the review SDK')
        self.assertTrue(all((sdk/'build-tools/35.0.1'/tool).is_file() for tool in ('apksigner', 'aapt')),
                        'Review SDK must contain build-tools 35.0.1 apksigner and aapt')
        java_home = Path(os.environ['JAVA_HOME']).expanduser() if os.environ.get('JAVA_HOME') else None
        if java_home is None:
            java_home = next((home for home in
                              (Path('/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home'),
                               Path('/usr/local/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home'))
                              if (home/'bin/java').is_file()), None)
        if java_home is None:
            import shutil
            java = shutil.which('java')
            java_home = Path(java).resolve().parent.parent if java else None
        self.assertIsNotNone(java_home, 'Set JAVA_HOME to the review JDK')
        self.assertTrue((java_home/'bin/java').is_file(), 'JAVA_HOME must contain bin/java')
        verify=OfficialVerifier(sdk, java_home)
        with self.assertRaisesRegex(ValueError,'signature rejected'):verify(apk,r)

if __name__=='__main__':unittest.main()
