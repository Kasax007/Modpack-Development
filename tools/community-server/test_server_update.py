#!/usr/bin/env python3
"""test_server_update.py: runs both ways of server_update.py (all, byhand) against a make-believe Bisect panel: a folder tree
in memory, no network. Run it after every change to server_update.py; prints one line per check, exit code 1 on a failure."""
import json, os, sys, tempfile, zipfile
from urllib.parse import parse_qs, unquote, urlparse

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import server_update as su  # noqa: E402

NOW = '2026-12-23T12:00:00'
FAILS = []


def check(name, ok, details=''):
    print('PASS' if ok else 'FAIL', name, '' if ok else details)
    if not ok:
        FAILS.append(name)


class Panel:
    """The calls server_update.py uses, on a dict {path: bytes}."""
    def __init__(self, files, players=0):
        self.f, self.power, self.players, self.calls, self.jar, self.catalog = dict(files), 'running', players, [], 'CF_old.jar', '1.0.0'
        self.pullable, self.refuse_stop, self.new_pack = {}, False, None

    def log(self, text):
        self.f['/logs/latest.log'] = self.f.get('/logs/latest.log', b'') + text.encode()

    def call(self, method, path, body=None):
        u = urlparse(path)
        p, q = u.path.split('/', 3)[-1] if u.path.count('/') > 2 else '', parse_qs(u.query)
        self.calls.append((method, p, body))
        ok = lambda x: (200, json.dumps(x))
        if p == 'resources':
            return ok({'attributes': {'current_state': self.power}})
        if p == '' and method == 'GET':
            return ok({'attributes': {'is_installing': False}})
        if p == 'startup':
            return ok({'data': [{'attributes': {'env_variable': 'SERVER_JARFILE', 'server_value': self.jar}}]})
        if p == 'minecraft/jars':
            return ok({'data': [{'attributes': {'id': su.JAR, 'name': 'Dreamcraft', 'modpack_version': self.catalog, 'updated_at': NOW}}]})
        if p == 'power':
            if body['signal'] == 'stop' and not self.refuse_stop:
                self.power = 'offline'
            if body['signal'] == 'start':
                self.power = 'running'
                self.f['/logs/latest.log'] = b'[new] start\nLoading 5 mods\nDone (12.3s)!\n'
                self.f.setdefault('/config/chunkloaders-common.toml', b'maxLoadedChunksPerPlayer = 25\ninactivityTimeout = 60')
            return 204, ''
        if p == 'command':
            if body['command'] == 'list':
                self.log(f'There are {self.players} of a max of 20 players online\n')
            return 204, ''
        if p == 'files/list':
            d = unquote(q['directory'][0]).rstrip('/') + '/'
            seen = {}
            for n, data in self.f.items():
                if n.startswith(d):
                    rest = n[len(d):]
                    seen[rest.split('/')[0]] = ('/' not in rest, len(data) if '/' not in rest else 0)
            return ok({'data': [{'attributes': {'name': n, 'is_file': a, 'size': s, 'modified_at': NOW}} for n, (a, s) in seen.items() if n != '.dir']})
        if p == 'files/contents':
            return (200, self.f[body['file']].decode()) if body['file'] in self.f else (400, 'DaemonConnectionException')
        if p == 'files/write':
            self.f[body['file']] = body['content'].rstrip('\n').encode()
            return 204, ''
        if p == 'files/create-folder':
            self.f[body['root'].rstrip('/') + '/' + body['name'] + '/.dir'] = b''
            return 204, ''
        if p == 'files/rename':
            for r in body['files']:
                a, b = '/' + r['from'], '/' + r['to']
                if a not in self.f:
                    return 400, 'no such file'
                self.f[b] = self.f.pop(a)
            return 204, ''
        if p == 'files/pull':
            self.f[body['directory'] + '/' + body['filename']] = self.pullable[body['url']]
            return 204, ''
        if p.endswith('/install'):
            assert body == {'type': 'update'}, body
            for n in [n for n in self.f if n.startswith('/config/')]:
                del self.f[n]
            for n, data in self.new_pack.items():
                self.f['/' + n] = data
            self.f.pop('/' + self.jar)
            self.jar = 'CF_new.jar'
            self.f['/CF_new.jar'] = b'x' * 617
            return 204, ''
        raise AssertionError((method, path))


def pack(path, files):
    with zipfile.ZipFile(path, 'w') as z:
        for n, data in files.items():
            z.writestr('Dreamcraft Server/' + n, data)


def setup(tmp, players=0, **server_changes):
    old = {'mods/a+1.jar': b'a1', 'mods/b-1.jar': b'b1', 'config/x.json': '{"v": 1}\n', 'config/gone.txt': 'old', 'config/same.txt': 'same'}
    new = {'mods/a+1.jar': b'a1', 'mods/b-2.jar': b'b2222', 'config/x.json': '{"v": 2, "name": "Käse"}\n', 'config/new/deep.txt': 'deep\n', 'config/same.txt': 'same'}
    pack(f'{tmp}/Old Server Pack.zip', old)
    pack(f'{tmp}/New Server Pack.zip', new)
    byt = lambda d: d if isinstance(d, bytes) else d.encode()
    live = {'/' + n: byt(d) for n, d in old.items()}
    live['/mods/a-1.jar'] = live.pop('/mods/a+1.jar')          # Bisect's spelling
    live.update({'/server.properties': b'server-port=25565\nmotd=hello', '/CF_old.jar': b'x' * 617, '/world/level.dat': b'w',
                 '/logs/latest.log': b'[old] start\nDone (9.9s)!\n', '/config/chunkloaders-common.toml': b'maxLoadedChunksPerPlayer = 25\ninactivityTimeout = 60',
                 '/config/voicechat/voicechat-server.properties': b'port=24454', '/config/fast-rtp.json': b'{\n "radius":2000,\n}', '/config/ledger.toml': b'[database]\nautoPurgeDays = -1\n',
                 '/world/serverconfig/openpartiesandclaims-server-claim-config.toml': b'playersByPlayers = true\nnaturalSpawnHostile = false'})
    live.update({k: byt(v) for k, v in server_changes.items()})
    panel = Panel(live, players)
    panel.new_pack = {n: byt(d) for n, d in new.items()}
    panel.pullable = {'https://example.invalid/b-2.jar': b'b2222'}
    su.bh._call = panel.call
    su.jar_url = lambda name, data, client=None: 'https://example.invalid/b-2.jar' if name == 'b-2.jar' else None

    def backup(self):
        assert panel.power == 'offline', 'backup while the server runs'
        panel.calls.append(('BACKUP', '', None))
    su.Server.backup = backup
    s = su.Server('test', '2.0.0', f'{tmp}/New Server Pack.zip', f'{tmp}/snap')
    return s, panel


def stop_reason(fn):
    try:
        fn()
    except SystemExit as e:
        return str(e)
    return None


def main():
    clock = [1e9]
    su.time.sleep = lambda s: clock.__setitem__(0, clock[0] + s)
    su.time.time = lambda: clock[0]
    if '-v' not in sys.argv:
        su.log = lambda *a: LOG.append(' '.join(map(str, a)))
    with tempfile.TemporaryDirectory() as tmp:
        old = f'{tmp}/Old Server Pack.zip'
        for way in ('byhand', 'all'):
            LOG.clear()
            s, p = setup(tmp)
            s.snapshot()
            p.catalog = '2.0.0' if way == 'all' else '1.0.0'
            why = stop_reason(lambda: s.byhand(old, 30) if way == 'byhand' else s.all(30))
            mods = sorted(n for n in p.f if n.startswith('/mods/'))
            check(f'{way}: runs through', why is None, f'{why} {LOG[-4:]}')
            check(f'{way}: exactly the mods of the new pack', mods == ['/mods/a+1.jar', '/mods/b-2.jar'], mods)
            check(f'{way}: the old jar is kept aside', '/alte-mods-vor-2.0.0/b-1.jar' in p.f)
            check(f'{way}: changed and new config files', 'Käse' in p.f.get('/config/x.json', b'').decode() and '/config/new/deep.txt' in p.f)
            check(f'{way}: server.properties and world stay', b'motd=hello' in p.f['/server.properties'] and p.f['/world/level.dat'] == b'w')
            check(f'{way}: community settings', b'= 100' in p.f['/config/chunkloaders-common.toml'] and (way == 'all' or (b'port=25566' in p.f['/config/voicechat/voicechat-server.properties']
                                                             and b'autoPurgeDays = 30' in p.f['/config/ledger.toml'])))
            check(f'{way}: backup before anything changes', [c[1] for c in p.calls if c[0] == 'BACKUP' or c[1] in ('files/pull', 'files/rename', 'files/write') or c[1].endswith('/install')][0] == '')
            check(f'{way}: a config the pack no longer has is not left in place', '/config/gone.txt' not in p.f)
            check(f'{way}: the server runs again', p.power == 'running')
            check(f'{way}: nobody on, so no countdown', not any('tellraw' in str(c[2]) for c in p.calls))
        # somebody is on
        s, p = setup(tmp, players=2)
        s.snapshot()
        check('byhand: without a countdown it does not disconnect players', 'players online' in (stop_reason(lambda: s.byhand(old)) or '') and p.power == 'running')
        s, p = setup(tmp, players=2)
        why = stop_reason(lambda: s.byhand(old, 30))
        said = [c[2]['command'] for c in p.calls if c[1] == 'command' and 'tellraw' in c[2]['command']]
        check('byhand: countdown with players, then the update', why is None and len(said) == 7 and 'in 30 minutes' in said[0], (why, len(said)))
        # nothing happens when a jar cannot be downloaded yet
        s, p = setup(tmp)
        su.jar_url = lambda *a: None
        check('byhand: stops before the shutdown when a new mod has no address', 'cannot be downloaded' in (stop_reason(lambda: s.byhand(old, 30)) or '') and p.power == 'running')
        # a damaged download leaves the server offline
        s, p = setup(tmp)
        p.pullable = {'https://example.invalid/b-2.jar': b'broken'}
        why = stop_reason(lambda: s.byhand(old, 30))
        check('byhand: a damaged jar keeps the server offline', 'missing' in (why or '') and p.power == 'offline' and '/mods/b-2.jar' not in p.f, why)
        # the catalog is not there yet
        s, p = setup(tmp)
        check('all: stops when the catalog is behind', 'catalog at 1.0.0' in (stop_reason(lambda: s.all(30)) or '') and p.power == 'running')
        # a data pack comes along (--put); the panel is busy (every 5th call: 429) and loses the connection now and then
        for d, n in (('one/data/one/function', 6), ('two/data/two/function', 6)):
            os.makedirs(f'{tmp}/packs/{d}', exist_ok=True)
            for i in range(n):
                with open(f'{tmp}/packs/{d}/f{i}.mcfunction', 'w') as fh:
                    fh.write(f'say {d} {i}\n')
        put = [(os.path.join(d, f), '/world/datapacks/' + os.path.relpath(os.path.join(d, f), f'{tmp}/packs'))
               for d, _, files in sorted(os.walk(f'{tmp}/packs')) for f in sorted(files)]
        for way in ('byhand', 'all'):
            s, p = setup(tmp)
            s.snapshot()
            s.extra, p.catalog = put, '2.0.0' if way == 'all' else '1.0.0'
            real, count, writes, lost = p.call, [0], [0], []

            def busy(method, path, body=None):
                count[0] += 1
                if count[0] % 5 == 0:
                    return 429, '{"errors": [{"detail": "Too Many Attempts."}]}'
                if 'files/write' in path:
                    writes[0] += 1
                    if writes[0] % 4 == 0:
                        lost.append(path)
                        raise ConnectionResetError('lost')
                return real(method, path, body)
            su.bh._call = busy
            why = stop_reason(lambda: s.byhand(old, 30) if way == 'byhand' else s.all(30))
            there = [r for l, r in put if p.f.get(r) == open(l, 'rb').read().strip()]
            check(f'{way}: runs through although the panel is busy', why is None and p.power == 'running', why)
            check(f'{way}: the 12 files of the data packs are there', len(there) == 12, there)
            check(f'{way}: they came before the start', max(i for i, c in enumerate(p.calls) if c[1] == 'files/write' and 'datapacks' in c[2]['file'])
                  < min(i for i, c in enumerate(p.calls) if c[1] == 'power' and c[2]['signal'] == 'start'))
            check(f'{way}: every folder is asked for once', sum(c[1] == 'files/create-folder' and c[2]['name'] == 'function' for c in p.calls) == 2)
            check(f'{way}: a lost connection was part of the test', lost, count)
        # a lost connection while a jar is moved: not repeated blindly, the server stays offline
        s, p = setup(tmp)
        real = p.call

        def broken(method, path, body=None):
            if 'files/rename' in path:
                raise ConnectionResetError('lost')
            return real(method, path, body)
        su.bh._call = broken
        LOG.clear()
        try:
            s.byhand(old, 30)
            why = None
        except ConnectionResetError:
            why = 'lost'
        check('byhand: a lost connection while a jar is moved keeps the server offline', why == 'lost' and p.power == 'offline' and (any('stays OFFLINE' in x for x in LOG) or '-v' in sys.argv), (why, p.power))
        su.bh._call = real
        why = stop_reason(lambda: s.byhand(old, None, warned=True))
        mods = sorted(n for n in p.f if n.startswith('/mods/'))
        check('byhand: a second start with --warned finishes the update', why is None and p.power == 'running' and mods == ['/mods/a+1.jar', '/mods/b-2.jar'], (why, p.power, mods))
        # dry run
        LOG.clear()
        s, p = setup(tmp, **{'/config/x.json': '{"v": 1, "mine": true}'})
        before = dict(p.f)
        s.byhand(old, dry=True)
        p.f['/logs/latest.log'] = before['/logs/latest.log']
        check('byhand --dry: changes nothing', p.f == before and p.power == 'running')
        check('byhand --dry: names a file changed on the server', any('CHANGED ON THE SERVER' in x and 'config/x.json' in x for x in LOG) or '-v' in sys.argv, LOG)
    print('all passed' if not FAILS else f'{len(FAILS)} failed: {FAILS}')
    sys.exit(1 if FAILS else 0)


LOG = []
if __name__ == '__main__':
    main()
