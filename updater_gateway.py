#!/usr/bin/env python3
"""Separate, opt-in update gateway. Never imported by the content gateway.

No credentials are created. Production requires existing dedicated credentials and
TLS material. Only the loopback operator listener can approve an exact release.
"""
import argparse
import hashlib
import fcntl
import stat
import socket
import hmac
import json
import os
from pathlib import Path
import re
import shutil
import ssl
import subprocess
import threading
from http.server import BaseHTTPRequestHandler, HTTPServer

PACKAGE = 'com.ian.frame'
CERT = '6de5177b13e1778b915c3a43860f86b643165b7f50ca453761d6d2af91e70f9e'
MAX_APK = 32 * 1024 * 1024
HEX = r'[0-9a-f]{64}'
FIELDS = {'schema', 'package', 'version', 'sha256', 'certificate', 'size'}


def validate_release(value):
    if not isinstance(value, dict) or set(value) != FIELDS:
        raise ValueError('Invalid release fields')
    if (type(value['schema']) is not int or value['schema'] != 1 or value['package'] != PACKAGE
            or value['certificate'] != CERT or type(value['version']) is not int
            or not 5 <= value['version'] <= 2147483647 or type(value['size']) is not int
            or not 0 < value['size'] <= MAX_APK or not isinstance(value['sha256'], str)
            or not re.fullmatch(HEX, value['sha256'])):
        raise ValueError('Invalid release')
    return value


def checked_descriptor(fd, private=True, directory=False):
    info = os.fstat(fd)
    if (info.st_uid != os.getuid() or
            not (stat.S_ISDIR(info.st_mode) if directory else stat.S_ISREG(info.st_mode)) or
            (info.st_mode & (0o077 if private else 0o022)) or
            (not directory and info.st_nlink != 1)):
        raise OSError('Unsafe updater filesystem permissions/owner/type')
    return fd


def secure_open(path, flags=os.O_RDONLY, private=True):
    fd = os.open(path, (flags & ~os.O_TRUNC) | os.O_NOFOLLOW | os.O_NONBLOCK | os.O_CLOEXEC, 0o600)
    try:
        checked_descriptor(fd, private)
        if flags & os.O_TRUNC: os.ftruncate(fd, 0)
        return os.fdopen(fd, 'wb' if flags & os.O_WRONLY else 'rb')
    except BaseException:
        os.close(fd)
        raise


def private_json(path):
    with secure_open(path) as src:
        return json.load(src)


def private_directory(path):
    # Check every ancestor without following symlinks. System/user-owned ancestors
    # may be traversable, but cannot be writable by another POSIX user/group.
    if '..' in Path(path).parts: raise OSError('Parent traversal in private path')
    path = Path(os.path.abspath(path))
    for parent in reversed((path, *path.parents)):
        fd = os.open(parent, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW | os.O_CLOEXEC)
        try:
            info = os.fstat(fd)
            if info.st_uid not in (0, os.getuid()) or info.st_mode & 0o022:
                raise OSError('Unsafe updater ancestor')
            if parent == path: checked_descriptor(fd, directory=True)
        finally: os.close(fd)
    return path


def atomic_json(path, value):
    tmp = path.with_suffix('.tmp')
    with secure_open(tmp, os.O_WRONLY | os.O_CREAT | os.O_TRUNC) as out:
        out.write(json.dumps(value, sort_keys=True).encode())
        out.flush()
        os.fsync(out.fileno())
    os.replace(tmp, path)
    fd = os.open(path.parent, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW)
    try: os.fsync(fd)
    finally: os.close(fd)


class OfficialVerifier:
    def __init__(self, sdk, java_home):
        self.tools = Path(sdk) / 'build-tools/35.0.1'
        self.java_home = str(java_home)

    def __call__(self, path, release):
        env = dict(os.environ, JAVA_HOME=self.java_home)
        # API23 requires a cryptographically valid v1 signature, not just a parsed cert.
        verify = subprocess.run([str(self.tools/'apksigner'), 'verify', '--min-sdk-version', '23',
                                 '--max-sdk-version', '23', '--verbose', '--print-certs', str(path)],
                                env=env, capture_output=True, text=True, timeout=30)
        digests = re.findall(r'^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]+)$', verify.stdout, re.M)
        if verify.returncode or [v.lower() for v in digests] != [CERT]:
            raise ValueError('APK signature rejected')
        badging = subprocess.run([str(self.tools/'aapt'), 'dump', 'badging', str(path)],
                                 capture_output=True, text=True, timeout=15, check=True).stdout
        package = re.search(r"^package: name='([^']+)' versionCode='(\d+)'", badging, re.M)
        minimum = re.search(r"^sdkVersion:'(\d+)'", badging, re.M)
        if not package or package.group(1) != PACKAGE or int(package.group(2)) != release['version'] or not minimum or int(minimum.group(1)) > 23:
            raise ValueError('APK identity rejected')


class UpdateStore:
    def __init__(self, directory, device_token, operator_token, verifier):
        if (not all(isinstance(t, str) and re.fullmatch(r'[A-Za-z0-9_-]{32,256}', t)
                    for t in (device_token, operator_token)) or device_token == operator_token):
            raise ValueError('Distinct dedicated update credentials required')
        self.directory = Path(directory).absolute()
        self.directory.mkdir(mode=0o700, parents=True, exist_ok=True)
        self.directory = private_directory(self.directory)
        self.owner = secure_open(self.directory/'owner.lock', os.O_WRONLY | os.O_CREAT)
        try:
            fcntl.flock(self.owner.fileno(), fcntl.LOCK_EX | fcntl.LOCK_NB)
            self.device_token, self.operator_token = device_token, operator_token
            self.verifier, self.lock = verifier, threading.RLock()
            self.index = self.directory/'index.json'
            self.closed = False
            # Validate all persistent entries before cleanup; never follow aliases.
            for entry in self.directory.iterdir():
                if entry.name != 'owner.lock':
                    with secure_open(entry): pass
            self.reload(initial=True)
            (self.directory/'incoming.part').unlink(missing_ok=True)
        except BaseException:
            self.owner.close()
            raise

    def close(self):
        with self.lock:
            self.closed = True
            self.owner.close()

    def reload(self, initial=False):
        if self.closed: raise OSError('Store owner closed')
        self.state = None
        try:
            state = private_json(self.index)
        except FileNotFoundError:
            if not initial:
                self.state = None
                raise OSError('Authoritative index missing')
            state = {'highwater': 4, 'release': None, 'previous': None, 'acks': {}}
            atomic_json(self.index, state)
        except (ValueError, TypeError) as e:
            self.state = None
            raise OSError('Authoritative index unreadable') from e
        try:
            if (set(state) != {'highwater', 'release', 'previous', 'acks'} or
                    type(state['highwater']) is not int or not 4 <= state['highwater'] <= 2147483647 or
                    not isinstance(state['acks'], dict)):
                raise ValueError('Invalid index')
            for item in ('release', 'previous'):
                if state[item] is not None:
                    validate_release(state[item])
                    if state[item]['version'] > state['highwater']: raise ValueError('Invalid highwater')
        except (TypeError, ValueError, KeyError) as e:
            self.state = None
            raise OSError('Authoritative index invalid') from e
        # Establish durability again before serving or mutating a reconciled
        # index. A persistently failing directory sync keeps every route closed.
        fd = os.open(self.directory, os.O_RDONLY | os.O_DIRECTORY | os.O_NOFOLLOW)
        try: os.fsync(fd)
        finally: os.close(fd)
        self.state = state
        return state

    def publish(self, state):
        try:
            atomic_json(self.index, state)
        except OSError:
            # All mutations share this path. A rename may have succeeded; stale
            # RAM is never reused by reads, approval, revoke or acknowledgement.
            self.state = None
            self.reload()
            raise
        self.reload()

    def approve(self, payload):
        if not isinstance(payload, dict) or set(payload) != {'release', 'apk'}:
            raise ValueError('Exact release and local APK required')
        release = validate_release(payload['release'])
        with self.lock:
            self.reload()
            if release['version'] <= self.state['highwater']:
                raise ValueError('Version must exceed every previously approved version')
            source = Path(payload['apk'])
            if not source.is_absolute() or source.is_symlink() or not source.is_file():
                raise ValueError('Regular absolute local APK required')
            if shutil.disk_usage(self.directory).free < 3 * MAX_APK:
                raise ValueError('Insufficient staging space')
            stage = self.directory/'incoming.part'
            try:
                digest = hashlib.sha256(); size = 0
                with secure_open(source, private=False) as src, secure_open(stage, os.O_WRONLY | os.O_CREAT | os.O_TRUNC) as out:
                    while True:
                        block = src.read(65536)
                        if not block: break
                        size += len(block)
                        if size > release['size']: raise ValueError('APK size rejected')
                        digest.update(block); out.write(block)
                    out.flush(); os.fsync(out.fileno())
                if size != release['size'] or digest.hexdigest() != release['sha256']:
                    raise ValueError('APK hash/size rejected')
                self.verifier(stage, release)
                os.replace(stage, self.directory/(release['sha256']+'.apk'))
                state = dict(self.state, highwater=release['version'], release=release,
                             previous=self.state['release'] or self.state['previous'])
                self.publish(state)
                keep = {r['sha256']+'.apk' for r in (state['release'], state['previous']) if r}
                for p in self.directory.glob('*.apk'):
                    if p.name not in keep: p.unlink()
            finally:
                stage.unlink(missing_ok=True)
                keep = {r['sha256']+'.apk' for r in (self.state['release'], self.state['previous']) if r} if self.state else {p.name for p in self.directory.glob('*.apk')}
                for path in self.directory.glob('*.apk'):
                    if path.name not in keep: path.unlink()
        return {'approved': release}

    def revoke(self):
        with self.lock:
            self.reload()
            state = dict(self.state, previous=self.state['release'] or self.state['previous'], release=None)
            self.publish(state)
        return {'revoked': True}

    def ack(self, value):
        if not isinstance(value, dict) or set(value) != {'sha256', 'version', 'phase'}:
            raise ValueError('Invalid acknowledgement')
        with self.lock:
            self.reload()
            r = self.state['release']
            if not r or value['sha256'] != r['sha256'] or type(value['version']) is not int or value['version'] != r['version'] or value['phase'] not in ('downloaded', 'installed', 'healthy'):
                raise ValueError('Acknowledgement does not match approved release')
            acks = dict(self.state['acks'])
            if value['sha256'] not in acks: acks = {value['sha256']: []}
            phases = list(acks[value['sha256']])
            if value['phase'] == 'healthy' and 'installed' not in phases: raise ValueError('Install readback required')
            if value['phase'] not in phases: phases.append(value['phase'])
            acks[value['sha256']] = phases
            state = dict(self.state, acks=acks)
            self.publish(state)
        return {'ok': True}


def make_handler(store, operator=False):
    class Handler(BaseHTTPRequestHandler):
        def log_message(self, *args): pass
        def answer(self, status, value):
            body = json.dumps(value).encode()
            self.send_response(status); self.send_header('Content-Type', 'application/json')
            self.send_header('Cache-Control', 'no-store'); self.send_header('Content-Length', str(len(body)))
            self.end_headers(); self.wfile.write(body)
        def auth(self):
            expected = store.operator_token if operator else store.device_token
            if operator and self.client_address[0] != '127.0.0.1':
                self.answer(403, {'error': 'Loopback required'}); return False
            if not hmac.compare_digest(self.headers.get('Authorization', '').encode('utf-8'), ('Bearer '+expected).encode('utf-8')):
                self.answer(401, {'error': 'Unauthorized'}); return False
            return True
        def setup(self):
            super().setup()
            self.connection.settimeout(getattr(self.server, 'header_timeout', 10))
            self.header_timer = threading.Timer(getattr(self.server, 'header_timeout', 10), interrupt_socket, (self.connection,))
            self.header_timer.daemon = True
            self.header_timer.start()
        def parse_request(self):
            try: return super().parse_request()
            finally: self.header_timer.cancel()
        def finish(self):
            self.header_timer.cancel()
            super().finish()
        def do_GET(self):
            if not self.auth(): return
            src = None
            status = 200
            try:
                with store.lock:
                    store.reload()
                    if operator and self.path == '/v1/status': value = store.state
                    elif not operator and self.path == '/v1/release': value = store.state['release']
                    elif not operator and re.fullmatch('/v1/apk/'+HEX+r'\.apk', self.path):
                        r = store.state['release']
                        if not r or self.path != '/v1/apk/'+r['sha256']+'.apk':
                            status, value = 404, {'error': 'Not found'}
                        else:
                            src = secure_open(store.directory/(r['sha256']+'.apk'))
                            if os.fstat(src.fileno()).st_size != r['size']: raise OSError('Artifact size changed')
                    else:
                        status, value = 404, {'error': 'Not found'}
                # The open inode stays valid if a later approval unlinks it. No
                # publication lock is held during any network write or APK stream.
                if src is None: self.answer(status, value); return
                self.connection.settimeout(10)
                self.send_response(200); self.send_header('Content-Length', str(r['size'])); self.send_header('Cache-Control', 'no-store'); self.end_headers()
                shutil.copyfileobj(src, self.wfile, 65536)
            except OSError:
                if src is None: self.answer(503, {'error': 'Storage unavailable'})
            finally:
                if src is not None: src.close()
        def do_POST(self):
            if not self.auth(): return
            allowed = ('/v1/approve', '/v1/revoke') if operator else ('/v1/ack',)
            if self.path not in allowed: self.answer(404, {'error': 'Not found'}); return
            try:
                n = int(self.headers.get('Content-Length', '0'))
                if self.headers.get('Transfer-Encoding') or not 0 < n <= 4096:
                    self.answer(413, {'error': 'Payload limit'}); return
                self.connection.settimeout(10)
                body = self.rfile.read(n)
                if len(body) != n: raise ValueError('Partial request')
                value = json.loads(body)
                operation = {'/v1/approve': store.approve, '/v1/ack': store.ack,
                             '/v1/revoke': lambda v: store.revoke() if v == {} else (_ for _ in ()).throw(ValueError())}[self.path]
                self.answer(200, operation(value))
            except (ValueError, TypeError, KeyError): self.answer(400, {'error': 'Request rejected'})
            except (OSError, subprocess.SubprocessError): self.answer(503, {'error': 'Storage or verifier unavailable'})
    return Handler


def interrupt_socket(peer):
    try: peer.shutdown(socket.SHUT_RDWR)
    except OSError: pass


class BoundedHTTPServer(HTTPServer):
    """Raw accept; nonblocking admission; bounded TLS/header/whole connection.

    Saturation closes excess peers immediately. This bounds resources, not LAN
    denial-of-service immunity; admitted silent peers expire independently.
    """
    def __init__(self, address, handler, tls=None, workers=8, handshake_timeout=5,
                 header_timeout=10, request_timeout=150):
        self.tls = tls
        self.handshake_timeout, self.header_timeout, self.request_timeout = handshake_timeout, header_timeout, request_timeout
        self.slots = threading.BoundedSemaphore(workers)
        self.active_lock = threading.Lock()
        self.active_count = 0
        super().__init__(address, handler)

    def process_request(self, request, address):
        if not self.slots.acquire(blocking=False):
            self.shutdown_request(request)
            return
        with self.active_lock: self.active_count += 1
        threading.Thread(target=self.serve_peer, args=(request, address), daemon=True).start()

    def serve_peer(self, peer, address):
        timer = None
        try:
            if self.tls:
                peer = self.tls.wrap_socket(peer, server_side=True, do_handshake_on_connect=False)
                peer.settimeout(self.handshake_timeout)
                timer = threading.Timer(self.handshake_timeout, interrupt_socket, (peer,))
                timer.daemon = True; timer.start()
                peer.do_handshake()
                timer.cancel()
            peer.settimeout(self.header_timeout)
            timer = threading.Timer(self.request_timeout, interrupt_socket, (peer,))
            timer.daemon = True; timer.start()
            self.finish_request(peer, address)
        except (OSError, ValueError): pass
        finally:
            if timer: timer.cancel()
            self.shutdown_request(peer)
            with self.active_lock: self.active_count -= 1
            self.slots.release()


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--config', type=Path, required=True)
    a = p.parse_args(); private_directory(a.config.absolute().parent); cfg = private_json(a.config)
    store = UpdateStore(cfg['data'], cfg['device_token'], cfg['operator_token'], OfficialVerifier(cfg['sdk'], cfg['java_home']))
    tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); tls.minimum_version = ssl.TLSVersion.TLSv1_2
    tls.load_cert_chain(cfg['tls_certificate'], cfg['tls_key'])
    remote = BoundedHTTPServer((cfg['bind'], cfg['port']), make_handler(store), tls=tls)
    operator = BoundedHTTPServer(('127.0.0.1', cfg['operator_port']), make_handler(store, True), workers=2)
    threading.Thread(target=operator.serve_forever, daemon=True).start()
    try: remote.serve_forever()
    finally: remote.server_close(); operator.shutdown(); operator.server_close(); store.close()

if __name__ == '__main__': main()
