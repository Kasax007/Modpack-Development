#!/usr/bin/env python3
"""server_update.py SERVER-ID VERSION SERVER-PACK.zip STEP [--snap DIR] [--dry] [--put LOCAL=/server/path]… [--from OLD.zip]

Moves the Dreamcraft Community Server on Bisect Hosting to a new pack version through Bisect's modpack catalog
(jar 3770, "Dreamcraft 26.3 Fabric"). Bisect builds its catalog entry from the server pack that is marked on
CurseForge, usually 25 to 30 minutes after the marking (V1.6.12: 2 hours). Uses tools/bisecthosting.py.

  check     catalog version, server state, players online, is_installing, start jar, the newest daily backups
  snapshot  saves server.properties, the mods list and the folder lists to DIR (default ./server-snapshot-VERSION)
  install   only when the catalog shows VERSION, the snapshot exists and nobody is online: stops the server, zips
            the world into /sicherung-vor-VERSION, installs the catalog jar with {"type": "update"} and waits until
            Bisect is done: is_installing is false, the start jar (SERVER_JARFILE) exists, the mods folder has not
            changed for a minute
  align     mods exactly as in the server pack, compared by URL-decoded name; Bisect's .disabled ones on again; files
            that are not in the pack go to /alte-mods-vor-VERSION; old CF_*.jar start jars too, never the current
            one; server.properties from the snapshot; the community settings (SETTINGS below) again. --dry only
            prints what it would do.
  start     starts the server and waits for a NEW logs/latest.log with "Done"; prints errors and the mod count
  all       install, align, start. When align or start fails, it still tries to start the server, so it is not
            left offline. With --announce N (minutes) and players online, it first counts down in the chat (30, 20,
            10, 5, 2 and 1 minutes before) and then updates with the players on it: stopping the server disconnects
            them (author 18.12.2026: "wenn ... niemand da ist oder sonst mit einem 30-Minuten-Timer das ankündigen").
  byhand    like all, but without the catalog, for a release that changes only a few mods and text files: compares the
            server pack with --from OLD.zip (the version that runs now), writes the text files that differ, and align
            swaps the jars. Bisect's panel goes on showing the old pack version; the next update through the catalog
            sorts that out. --dry only prints what differs and whether somebody changed one of the files on the server.
  announce  only the countdown (N minutes, default 30)
  --put     writes a local file to the server at the end of align, so before the start: a config that has to be right
            at the first start and that the install removes (it keeps only the configs of the pack)
  settings  only the community settings (SETTINGS below), also while the server runs; all() runs it after the start
            again, because the install removes configs the pack does not have and the mods write their defaults

Lessons of the V1.6.12 update (17.12.2026), all handled here:
  - Bisect reports a running modpack install in attributes.is_installing, not in attributes.status. The first try
    started aligning 23 s after the install call, while Bisect was still installing, and the server did not start.
    A clean install takes about 30 s.
  - Bisect has written jar names URL-encoded before ('+' as %2b, ' ' as %20). Names are compared decoded.
  - The install sets SERVER_JARFILE to the new start jar (CF_Dreamcraft263_<version>.jar, 617 bytes); it must stay.
  - The install writes the pack's configs over the server's: everything in SETTINGS is written again.
  - A start counts only with a new latest.log: the old log still holds the last "Done".
Never wipe, reset or delete on the server without the user's explicit consent; this script only moves files.
"""
import datetime, hashlib, json, os, re, sys, time, urllib.error, urllib.request, zipfile
from urllib.parse import quote, unquote

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..'))
import bisecthosting as bh  # noqa: E402

JAR = 3770
CATALOG_NAME = 'Dreamcraft'


def log(*a):
    print(time.strftime('%H:%M:%S', time.gmtime()), *a, flush=True)


# --- community settings that live outside the server pack (see README.md) --------------------------------------------

def _set_lines(text, pairs):
    """pairs: (regex for 'key = value' or 'key=value' lines, replacement value); returns (new text, changes, missing)."""
    changes, missing = [], []
    for key, sep, value in pairs:
        pat = re.compile(r'(?m)^(\s*' + re.escape(key) + r'\s*' + re.escape(sep.strip()) + r'\s*)(.*?)\s*$')
        m = pat.search(text)
        if not m:
            missing.append(key)
            continue
        if m.group(2) != value:
            changes.append(f'{key}: {m.group(2)} -> {value}')
            text = text[:m.start()] + m.group(1) + value + text[m.end():]
    return text, changes, missing


SETTINGS = [
    # (server path, list of (key, separator, value)) - values as the files write them
    ('/config/chunkloaders-common.toml', [('maxLoadedChunksPerPlayer', ' = ', '100'), ('inactivityTimeout', ' = ', '4320')]),
    ('/config/voicechat/voicechat-server.properties', [('port', '=', '25566')]),
    ('/world/serverconfig/openpartiesandclaims-server-claim-config.toml',
     [('playersByPlayers', ' = ', 'false'), ('naturalSpawnHostile', ' = ', 'false')]),
    # /rtp up to 10,000 blocks away (author 20.12.2026; the pack's default is 2000, minRadius 300 stays)
    ('/config/fast-rtp.json', [('"radius"', ':', '10000,')]),
    # Ledger forgets entries older than 30 days (author 23.12.2026; default -1 = never, the database only grows)
    ('/config/ledger.toml', [('autoPurgeDays', ' = ', '30')]),
]


def _read_retry(sid, path, tries=3):
    """Reads a server file, retrying briefly. The panel answers 400 DaemonConnectionException for a file that is not
    there, too: Bisect's update replaces config/ with the pack's, so a config the pack does not have (chunk loaders) is
    missing until the mod writes its defaults on start. That is why all() applies the settings again after the start."""
    for i in range(tries):
        try:
            return bh.read(sid, path)
        except Exception as e:
            err = e
            time.sleep(3 * (i + 1))
    raise err


def apply_settings(sid, dry):
    for path, pairs in SETTINGS:
        try:
            text = _read_retry(sid, path)
        except Exception as e:
            log('settings: NOT CHECKED, cannot read', path, str(e)[:100], '- run "align" or apply_settings again')
            continue
        new, changes, missing = _set_lines(text, pairs)
        if missing:
            log('settings:', path, 'has no line for', missing)
        if changes:
            log('settings:', path, changes, '(dry run)' if dry else '')
            if not dry:
                bh.write(sid, path, new)
    want = open(os.path.join(HERE, 'servercore-config.yml')).read()
    try:
        have = bh.read(sid, '/config/servercore/config.yml')
    except Exception:
        have = ''
    # ServerCore rewrites the file with its comments on start: compare the dynamic settings only
    if _servercore_values(have) != _servercore_values(want):
        log('settings: ServerCore community config', '(dry run)' if dry else 'written')
        if not dry:
            bh.mkdir(sid, '/config/servercore')
            bh.write(sid, '/config/servercore/config.yml', want)


def _servercore_values(text):
    """The dynamic settings in their order and the default values, without comments."""
    text = '\n'.join(line for line in text.splitlines() if not line.lstrip().startswith('#'))
    return (re.findall(r"setting: '?(\w+)'?\s+max: (\d+)\s+min: (\d+)", text),
            sorted(re.findall(r'(?m)^\s+(MOBCAP_PERCENTAGE|CHUNK_TICK_DISTANCE): (\d+)', text)))


# --- panel helpers ------------------------------------------------------------------------------------------------------

def mod_key(name):
    """A mod jar's name the way the server pack spells it, whatever Bisect or a download site made of it: URL escapes
    (%2B, %20), '+' written as '-' (CurseForge stores QuestIcons-1.3.9+26.3.jar as QuestIcons-1.3.9-26.3.jar) and a
    '.disabled' suffix. V1.7.1 (18.12.2026): the exact match moved Quest Icons and Beach Craft out of mods/."""
    return re.sub(r'(\.disabled)+$', '', unquote(name)).replace('+', '-')


UA = {'User-Agent': 'Kasax007-admin/1.0'}


OWN_PROJECTS = (690531, 1010922, 1758309)   # Quest Icons, Beach Craft, Tamacraft: not in pack/mods.json


def jar_url(name, data, client_zip=None):
    """A public download address of this exact jar: Modrinth by its SHA-1, else CurseForge by pack/mods.json, else
    (the author's own mods) by the client pack's manifest and the file name CurseForge gives."""
    sha1 = hashlib.sha1(data).hexdigest()
    try:
        with urllib.request.urlopen(urllib.request.Request(f'https://api.modrinth.com/v2/version_file/{sha1}', headers=UA),
                                    timeout=30) as r:
            v = json.load(r)
        return next(f['url'] for f in v['files'] if f['hashes'].get('sha1') == sha1)
    except Exception:
        pass
    mods = json.load(open(os.path.join(HERE, '..', '..', 'pack', 'mods.json')))
    mods = mods if isinstance(mods, list) else mods.get('mods', mods)
    m = next((m for m in mods if m.get('file') == name and m.get('fileID')), None)
    if not m and client_zip and os.path.exists(client_zip):
        for f in json.loads(zipfile.ZipFile(client_zip).read('manifest.json'))['files']:
            if f['projectID'] in OWN_PROJECTS:
                try:
                    with urllib.request.urlopen(urllib.request.Request(
                            f'https://www.curseforge.com/api/v1/mods/{f["projectID"]}/files/{f["fileID"]}', headers=UA),
                            timeout=30) as r:
                        fname = (json.load(r).get('data') or {}).get('fileName', '')
                except Exception:
                    continue
                if mod_key(fname) == mod_key(name):
                    m = f
                    break
    if not m:
        return None

    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *a, **k):
            return None
    try:
        urllib.request.build_opener(NoRedirect).open(urllib.request.Request(
            f'https://www.curseforge.com/api/v1/mods/{m["projectID"]}/files/{m["fileID"]}/download', headers=UA), timeout=30)
    except urllib.error.HTTPError as e:
        return e.headers.get('Location') if e.code in (301, 302, 303, 307, 308) else None
    return None


class Server:
    def __init__(self, sid, version, zip_path, snap):
        self.sid, self.version, self.zip, self.snap = sid, version, zip_path, snap
        self.old = f'/alte-mods-vor-{version}'
        self.extra = []

    def state(self):
        return bh.get(f'/servers/{self.sid}/resources')['attributes']['current_state']

    def attrs(self):
        return bh.get(f'/servers/{self.sid}')['attributes']

    def catalog(self):
        st, txt = bh.call('GET', f'/servers/{self.sid}/minecraft/jars?name={CATALOG_NAME}&fuzzy=1&per_page=10')
        for x in json.loads(txt).get('data', []):
            if str(x['attributes']['id']) == str(JAR):
                return x['attributes']
        return None

    def jarfile(self):
        st, txt = bh.call('GET', f'/servers/{self.sid}/startup')
        for v in json.loads(txt).get('data', []):
            a = v.get('attributes', v)
            if a.get('env_variable') == 'SERVER_JARFILE':
                return a.get('server_value')
        return None

    def files(self, path):
        return [(n, sz, t) for n, f, sz, t in bh.ls(self.sid, path) if f]

    def rename(self, frm, to):
        st, txt = bh.call('PUT', f'/servers/{self.sid}/files/rename', {'root': '/', 'files': [{'from': frm, 'to': to}]})
        if st not in (200, 204):
            raise RuntimeError(f'rename {frm} -> {to}: {st} {txt[:200]}')

    def players_online(self):
        """Asks the server with /list; None when the server is off or does not answer."""
        if self.state() != 'running':
            return None
        # The panel refuses to open a big file (FileSizeTooLargeException): after a day the log is too large to read.
        # V1.7.2 (19.12.2026): that ended the chain right after "Updating now". Then the player files tell it.
        try:
            mark = len(bh.read(self.sid, '/logs/latest.log'))
            bh.call('POST', f'/servers/{self.sid}/command', {'command': 'list'})
            time.sleep(4)
            m = re.search(r'There are (\d+) of a max', bh.read(self.sid, '/logs/latest.log')[mark:])
        except RuntimeError:
            return self.saved_lately()
        return int(m.group(1)) if m else self.saved_lately()

    def saved_lately(self, seconds=330):
        """Players on, told by their files: the server saves everybody who is on every 5 minutes, and once more when they
        leave. Somebody who left within the last minutes still counts, so the number is never too low."""
        try:
            rows = bh.ls(self.sid, '/world/players/data')
        except Exception as e:
            log('players online: unknown (', str(e)[:90], ')')
            return None
        now = datetime.datetime.now(datetime.timezone.utc).replace(tzinfo=None)   # bh.ls gives UTC without the zone
        return sum(1 for n, f, sz, t in rows if f and n.endswith('.dat')
                   and (now - datetime.datetime.fromisoformat(t)).total_seconds() < seconds)

    def pack_mods(self):
        z = zipfile.ZipFile(self.zip)
        return {os.path.basename(n) for n in z.namelist() if '/mods/' in n and n.endswith('.jar')}

    def pack_files(self, zip_path=None):
        """{path below the server folder: bytes} of everything in a server pack except its mods."""
        z = zipfile.ZipFile(zip_path or self.zip)
        names = [n for n in z.namelist() if not n.endswith('/')]
        top = names[0].split('/', 1)[0] + '/'
        top = top if all(n.startswith(top) for n in names) else ''
        return {n[len(top):]: z.read(n) for n in names if not n[len(top):].startswith('mods/')}

    # --- steps ----------------------------------------------------------------------------------------------------------

    def check(self):
        a = self.catalog()
        log('catalog:', a and a['name'], a and a['modpack_version'], 'updated', a and a['updated_at'])
        at = self.attrs()
        jf = self.jarfile()
        root = {n for n, *_ in self.files('/')}
        log('server:', self.state(), '| players online:', self.players_online(), '| is_installing:',
            at.get('is_installing'), '| start jar:', jf, 'present' if jf in root else 'MISSING')
        for b in bh.backups(self.sid)[:3]:
            log('backup:', json.dumps(b)[:200])

    def snapshot(self):
        os.makedirs(self.snap, exist_ok=True)
        text = _read_retry(self.sid, '/server.properties')   # read first: an error must not leave an empty file behind
        if 'server-port=' not in text:
            sys.exit('STOP: server.properties looks wrong, no snapshot')
        open(f'{self.snap}/server.properties', 'w').write(text)
        json.dump(bh.ls(self.sid, '/mods'), open(f'{self.snap}/mods.json', 'w'), indent=0)
        json.dump({'world/datapacks': bh.ls(self.sid, '/world/datapacks'), 'wover-packs': bh.ls(self.sid, '/wover-packs'),
                   'root': bh.ls(self.sid, '/')}, open(f'{self.snap}/folders.json', 'w'), indent=0)
        log('snapshot ->', self.snap)

    def backup(self):
        """The world as a zip on the server, in /sicherung-vor-VERSION."""
        import urllib.request
        if self.state() != 'offline':
            sys.exit('STOP: the server runs')
        before = {n for n, *_ in bh.ls(self.sid, '/')}
        req = urllib.request.Request(bh.BASE + f'/servers/{self.sid}/files/compress', method='POST', headers=bh.HEAD,
                                     data=json.dumps({'root': '/', 'files': ['world']}).encode())
        try:
            with urllib.request.urlopen(req, timeout=1200) as r:
                log('compress world:', r.status)
        except Exception as e:
            log('compress world: no answer yet', str(e)[:120])
        name, last = None, -1
        for _ in range(120):
            new = [(n, sz) for n, f, sz, _ in bh.ls(self.sid, '/') if f and n.startswith('archive-') and n not in before]
            if new:
                name, size = new[0]
                if size == last and size > 0:
                    break
                last = size
            time.sleep(15)
        if not name or last < 500e6:
            sys.exit(f'STOP: no world archive ({name}, {last} bytes)')
        bh.mkdir(self.sid, f'/sicherung-vor-{self.version}')
        self.rename(name, f'sicherung-vor-{self.version}/world-{name}')
        log(f'world archive: /sicherung-vor-{self.version}/world-{name}, {last / 2**30:.2f} GB')

    def say(self, parts):
        """One chat line for everybody: parts = [(text, colour), ...]."""
        comp = '[' + ','.join('{text:"%s",color:"%s"}' % (t.replace('"', "'"), c) for t, c in parts) + ']'
        st, txt = bh.call('POST', f'/servers/{self.sid}/command', {'command': 'tellraw @a ' + comp})
        log('chat:', ''.join(t for t, _ in parts), '->', st)

    def announce(self, minutes=30):
        """Counts down in the chat before the update: 30, 20, 10, 5, 2 and 1 minutes before (only the marks that fit)."""
        tag = ('[Dreamcraft] ', 'gold')
        end = time.time() + minutes * 60
        for m in [m for m in (30, 20, 10, 5, 2, 1) if m <= minutes]:
            while time.time() < end - m * 60:
                time.sleep(5)
            if m == minutes:
                self.say([tag, (f'The server updates to Dreamcraft {self.version} in {m} minutes and is offline for about '
                                '10 minutes. ', 'yellow'),
                          ('Then update your modpack to ' + self.version + ' in the CurseForge app to join again.', 'aqua')])
            else:
                self.say([tag, (f'Update to {self.version} in {m} minute{"s" if m > 1 else ""}.', 'yellow')])
        while time.time() < end:
            time.sleep(5)
        self.say([tag, (f'Updating now - see you in a few minutes on {self.version}!', 'yellow')])
        time.sleep(5)

    def stop(self, announced=False):
        """Stops the server, only with a usable snapshot and only when nobody is on or the countdown has run."""
        if not os.path.exists(f'{self.snap}/server.properties') or 'server-port=' not in open(
                f'{self.snap}/server.properties').read():
            sys.exit(f'STOP: no usable snapshot in {self.snap} (run "snapshot" first)')
        n = self.players_online()
        if (n or (n is None and self.state() == 'running')) and not announced:
            sys.exit(f'STOP: {n} players online (use --announce MINUTES)')
        if self.state() != 'offline':
            log('stop:', bh.call('POST', f'/servers/{self.sid}/power', {'signal': 'stop'})[0])
            for _ in range(60):
                time.sleep(5)
                if self.state() == 'offline':
                    break
        if self.state() != 'offline':
            sys.exit('STOP: the server did not stop')

    def changes(self, old_zip):
        """What differs between two server packs besides the mods: ({path: new text}, [paths that are gone])."""
        old, new = self.pack_files(old_zip), self.pack_files()
        write = {}
        for path, data in sorted(new.items()):
            if old.get(path) != data:
                try:
                    write[path] = data.decode('utf-8')
                except UnicodeDecodeError:
                    sys.exit(f'STOP: {path} is not a text file, only the catalog can bring it')
        return write, sorted(set(old) - set(new))

    def write_changes(self, old_zip, dry=False):
        """The changed text files of the pack, each read back. Files the new pack no longer has go to /alte-mods-vor-…"""
        write, gone = self.changes(old_zip)
        old = self.pack_files(old_zip)
        for path, text in write.items():
            try:
                have = _read_retry(self.sid, '/' + path, 1)
            except Exception:
                have = None
            before = old[path].decode('utf-8', 'replace') if path in old else None
            note = ('new' if have is None else 'already there' if have.split() == text.split() else
                    'as in the old pack' if before is not None and have.split() == before.split() else
                    'CHANGED ON THE SERVER, the pack\'s version replaces it')
            log('write' + (' (dry run)' if dry else ''), path, len(text), 'characters |', note)
            if dry or note == 'already there':
                continue
            bh.mkdir(self.sid, os.path.dirname('/' + path))
            bh.write(self.sid, '/' + path, text)
            if bh.read(self.sid, '/' + path).strip() != text.strip():
                sys.exit(f'STOP: {path} was not written')
        for path in gone:
            log('no longer in the pack' + (' (dry run)' if dry else ''), path)
            if not dry:
                bh.mkdir(self.sid, os.path.dirname(f'{self.old}/{path}'))
                try:
                    self.rename(path, f'{self.old[1:]}/{path}')
                except RuntimeError as e:
                    log('  ', str(e)[:160])

    def install(self, announced=False):
        a = self.catalog()
        if not a or a['modpack_version'] != self.version:
            sys.exit(f'STOP: catalog at {a and a["modpack_version"]}, not {self.version}')
        self.stop(announced)
        self.backup()
        st, txt = bh.call('POST', f'/servers/{self.sid}/minecraft/jars/{JAR}/install', {'type': 'update'})
        log('install (update, on top):', st, txt[:200])
        if st not in (200, 202, 204):
            sys.exit('STOP: install refused')
        t0, last, since, seen = time.time(), None, time.time(), False
        while time.time() - t0 < 25 * 60:
            time.sleep(10)
            try:
                inst = self.attrs().get('is_installing')
                jf = self.jarfile()
                root = {n for n, *_ in self.files('/')}
                ms = self.files('/mods')
            except Exception as e:   # the file list answers 409 while Bisect installs
                log('waiting:', str(e)[:100])
                continue
            seen |= bool(inst)
            now = (inst, jf, jf in root, len(ms), max((t for *_, t in ms), default=None))
            if now != last:
                log('is_installing', inst, '| start jar', jf, 'present' if jf in root else 'missing', '| mods', now[3],
                    '| newest', now[4])
                if not inst and now[3] > len(self.pack_mods()) + 5:
                    log('NOTE: more jars than the server pack has - Bisect installed the client pack (is the server '
                        'pack marked on CurseForge?); align sorts out the client mods and pulls the server-only ones')
                last, since = now, time.time()
            if not inst and jf in root and time.time() - since >= 60:
                log(f'install finished after {time.time() - t0:.0f} s (is_installing seen: {seen})')
                return
        sys.exit('STOP: the install did not finish in 25 minutes')

    def align(self, dry=False):
        if not dry and self.state() != 'offline':
            sys.exit('STOP: the server runs')
        if self.attrs().get('is_installing'):
            sys.exit('STOP: Bisect is still installing')
        jf = self.jarfile()
        root = self.files('/')
        if jf not in {n for n, *_ in root}:
            sys.exit(f'STOP: start jar {jf} missing')
        want = self.pack_mods()
        if not dry:
            bh.mkdir(self.sid, self.old)
        by_key = {}
        for w in sorted(want):
            by_key.setdefault(mod_key(w), w)
        have, moves, renames = {}, [], []
        # the exact names first: with the same jar in the folder under two spellings, the second one goes aside
        for n in sorted((n for n, *_ in self.files('/mods')), key=lambda n: (n not in want, n)):
            target = by_key.get(mod_key(n))
            if target and target not in have:
                have[target] = n
                if n != target:
                    renames.append((f'mods/{n}', f'mods/{target}'))
            else:
                moves.append((f'mods/{n}', f'{self.old[1:]}/{n}'))
        for n, sz, t in root:
            if n.startswith('CF_') and n.endswith('.jar') and n != jf:
                moves.append((n, f'{self.old[1:]}/{n}'))
        for frm, to in moves + renames:
            log('move' + (' (dry run)' if dry else ''), frm, '->', to)
            if not dry:
                self.rename(frm, to)
        if not dry:                                    # what really lies in the folder now
            have = {n for n, *_ in self.files('/mods')} & want
        missing = sorted(want - set(have))
        log(f'mods: {len(have)} of {len(want)} from the server pack, missing {missing}')
        if missing and not dry:
            missing = self.pull_missing(missing)
        now = bh.read(self.sid, '/server.properties')
        before = open(f'{self.snap}/server.properties').read() if os.path.exists(f'{self.snap}/server.properties') else None
        if before is None and not dry:
            sys.exit(f'STOP: no snapshot in {self.snap}')
        if before is not None and now.strip() != before.strip():
            log('server.properties: back to the snapshot', '(dry run)' if dry else '')
            if not dry:
                bh.write(self.sid, '/server.properties', before)
        apply_settings(self.sid, dry)
        made = set()
        for local, remote in self.extra:
            log('put', local, '->', remote, '(dry run)' if dry else '')
            if not dry:
                folder = os.path.dirname(remote)
                if folder not in made:                  # once per folder: a data pack has many files, the panel counts calls
                    bh.mkdir(self.sid, folder)
                    made.add(folder)
                bh.write(self.sid, remote, open(local).read())
                if bh.read(self.sid, remote).strip() != open(local).read().strip():
                    sys.exit(f'STOP: {remote} was not written')
        if missing and not dry:
            sys.exit(f'STOP: {len(missing)} mods of the server pack are missing')

    def pull_missing(self, names):
        """The server downloads the jars the install left out (Bisect builds its catalog from the client pack while the
        server pack is not marked yet: then the server-only mods are missing). Only the exact jar of the server pack:
        found on Modrinth by its SHA-1 or on CurseForge by pack/mods.json, checked by its size. Returns what is still
        missing."""
        z = zipfile.ZipFile(self.zip)
        paths = {os.path.basename(n): n for n in z.namelist() if '/mods/' in n and n.endswith('.jar')}
        for name in names:
            data = z.read(paths[name])
            url = jar_url(name, data, self.zip.replace(' Server Pack.zip', '.zip'))
            if not url:
                log('pull', name, ': no download address found')
                continue
            st, txt = bh.call('POST', f'/servers/{self.sid}/files/pull',
                              {'url': url, 'directory': '/mods', 'filename': name, 'foreground': True})
            got = {n: sz for n, sz, t in self.files('/mods')}.get(name)
            log('pull', name, ':', st, '| size', got, 'of', len(data))
            if got is not None and got != len(data):
                self.rename(f'mods/{name}', f'{self.old[1:]}/{name}.bad')
        have = {n for n, sz, t in self.files('/mods')}
        still = [n for n in names if n not in have]
        log(f'mods after pulling: missing {still}')
        return still

    def start(self):
        try:
            first = bh.read(self.sid, '/logs/latest.log').splitlines()[:1]
        except Exception:
            first = None
        if self.state() == 'offline':
            log('start:', bh.call('POST', f'/servers/{self.sid}/power', {'signal': 'start'})[0])
        t0, text = time.time(), ''
        while time.time() - t0 < 900:
            time.sleep(10)
            try:
                text = bh.read(self.sid, '/logs/latest.log')
            except Exception:
                continue
            if text.splitlines()[:1] != first and 'Done (' in text:
                break
            if time.time() - t0 > 90 and self.state() == 'offline':
                break
        new = text.splitlines()[:1] != first
        m = re.search(r'Done \(([\d.]+)s\)', text) if new else None
        log('state', self.state(), '| new log', new, '| Done', m and m.group(1), 's | mods',
            re.findall(r'Loading (\d+) mods', text) if new else None)
        if new:
            for line in text.splitlines():
                if '/ERROR]' in line or 'Missing data pack' in line:
                    log('  ', line[:240])
        if not m:
            sys.exit('STOP: the server did not come up')

    def reachable(self):
        """byhand: every new jar needs a download address before anybody is disconnected."""
        z = zipfile.ZipFile(self.zip)
        paths = {os.path.basename(n): n for n in z.namelist() if '/mods/' in n and n.endswith('.jar')}
        have = {mod_key(n) for n, *_ in self.files('/mods')}
        ok = True
        for name in sorted(n for n in paths if mod_key(n) not in have):
            url = jar_url(name, z.read(paths[name]), self.zip.replace(' Server Pack.zip', '.zip'))
            log('new mod', name, '|', 'download address found' if url else 'NO DOWNLOAD ADDRESS')
            ok &= bool(url)
        return ok

    def byhand(self, old_zip, announce=None, warned=False, dry=False):
        ok = self.reachable()
        if dry:
            log('players online:', self.players_online())
            self.write_changes(old_zip, dry=True)
            self.align(dry=True)
            return
        if not ok:
            sys.exit('STOP: a new mod cannot be downloaded yet (is it approved on CurseForge?)')
        self.changes(old_zip)                        # stops here when a changed file is not text
        self.all(announce, warned, old_zip)

    def all(self, announce=None, warned=False, old_zip=None):
        # warned: the countdown already ran (a second start after a STOP right after "Updating now")
        # old_zip: without the catalog (byhand)
        announced = warned
        if announce and not warned:
            a = self.catalog() if not old_zip else {'modpack_version': self.version}
            if not a or a['modpack_version'] != self.version:
                sys.exit(f'STOP: catalog at {a and a["modpack_version"]}, not {self.version}')
            n = self.players_online()
            # None while the server runs means /list did not answer: maybe somebody is on, so count down as well
            if n or (n is None and self.state() == 'running'):
                log('players online:', n, '- counting down', announce, 'minutes first')
                self.announce(announce)
                announced = True
        if old_zip:
            self.stop(announced)
            self.backup()
        else:
            self.install(announced)
        try:
            if old_zip:
                self.write_changes(old_zip)
            self.align()
        except (SystemExit, Exception) as e:
            # V1.7.1 (18.12.2026): started without Quest Icons and Beach Craft. Blocks, items and mobs of a missing mod
            # are gone for good once a chunk or a player is saved, so the server stays offline until the mods are there
            log('align:', e, '- the server stays OFFLINE (a world without a mod of the pack loses its blocks and items)')
            raise
        self.start()
        # configs the install removed exist again now (the mods write their defaults on start); Chunk Loaders reads
        # its file again when it changes (SuperMartijn642's config lib watches it), so no restart is needed
        log('settings after the start:')
        apply_settings(self.sid, False)


def main(argv):
    if len(argv) < 5:
        sys.exit(__doc__)
    sid, version, zip_path, step = argv[1:5]
    snap = argv[argv.index('--snap') + 1] if '--snap' in argv else f'./server-snapshot-{version}'
    s = Server(sid, version, zip_path, snap)
    announce = int(argv[argv.index('--announce') + 1]) if '--announce' in argv else None
    s.extra = [tuple(argv[i + 1].split('=', 1)) for i, v in enumerate(argv) if v == '--put']
    if step == 'align':
        s.align(dry='--dry' in argv)
    elif step == 'byhand':
        if '--from' not in argv:
            sys.exit('byhand needs --from OLD-SERVER-PACK.zip')
        s.byhand(argv[argv.index('--from') + 1], announce, warned='--warned' in argv, dry='--dry' in argv)
    elif step == 'all':
        s.all(announce, warned='--warned' in argv)
    elif step == 'announce':
        s.announce(announce or 30)
    elif step == 'settings':
        apply_settings(sid, '--dry' in argv)
    else:
        getattr(s, step)()


if __name__ == '__main__':
    main(sys.argv)
