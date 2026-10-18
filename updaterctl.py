#!/usr/bin/env python3
"""Dedicated loopback-only updater approval. Never uses the content/read token."""
import argparse
import json
from pathlib import Path
import urllib.request

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs): return None

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--config', type=Path, required=True, help='Private updater operator config (mode 600)')
    sub = p.add_subparsers(dest='command', required=True)
    approve = sub.add_parser('approve')
    approve.add_argument('--apk', type=Path, required=True)
    approve.add_argument('--sha256', required=True, help='Explicit reviewed APK hash; never inferred')
    approve.add_argument('--version', type=int, required=True)
    approve.add_argument('--size', type=int, required=True)
    sub.add_parser('status'); sub.add_parser('revoke')
    a = p.parse_args()
    from updater_gateway import private_json, private_directory
    private_directory(a.config.absolute().parent)
    cfg = private_json(a.config)
    body = None
    if a.command == 'approve':
        from updater_gateway import PACKAGE, CERT, validate_release
        release = validate_release(dict(schema=1, package=PACKAGE, certificate=CERT, version=a.version, size=a.size, sha256=a.sha256))
        body = {'release': release, 'apk': str(a.apk.resolve())}
    elif a.command == 'revoke': body = {}
    url = 'http://127.0.0.1:'+str(int(cfg['operator_port']))+'/v1/'+a.command
    req = urllib.request.Request(url, data=None if body is None else json.dumps(body).encode(),
                                 headers={'Authorization': 'Bearer '+cfg['operator_token'], 'Content-Type': 'application/json'})
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), NoRedirect())
    try:
        with opener.open(req, timeout=60) as r: print(r.read().decode())
    except Exception: raise SystemExit('Updater request rejected or unavailable; inspect status before retrying')

if __name__ == '__main__': main()
