"""release_check.py - the Dreamcraft release check. Run it on the finished zips before every upload.

    python3 tools/dctest/release_check.py --client-zip C.zip --server-zip S.zip --jars DIR [--out DIR]
            [--baseline DIR | --no-baseline] [--only static,world,crafting,cooking,crates,keys,rejoin,server] [--lock FILE]
        more groups for --only: rejoin_server = only the server part of rejoin; update = only start 3 of the server
        pack (the last release's world); update_world = the same without the test client
    python3 tools/dctest/release_check.py --promote OUT      after the upload: OUT/baseline becomes the last release

What is checked (one FAIL = no upload):
1. Release files (continuity.py, seconds): same version in both zips, same quest book and shared configs in client and
   server pack, no player files in the client overrides (options, servers, saves, waypoints, ...), no world or player
   files in the server pack. Against the last release (its baseline): no chapter, quest, task or reward id gone (quest
   progress and claimed rewards are stored under them), no mod gone (client and server pack).
2. Test client: the overrides of the candidate client zip plus, for every mod in its manifest, the client jar from DIR
   (pack/mods.json; the author's own mods by mod id, see OWN; Fabric API comes from the dev run, server-only jars stay
   out). A jar that is missing or older than the manifest fails. Client and server pack must have the same version of
   every mod they share. The test client runs like a player's game (-Pnodev: no dev-only debug items).
3. Singleplayer, one game each:
   - world: a new world like from the menu (created, drawn, the pack's worldgen in the overworld, Nether and End, the
     Endless Sea exists), J opens the quest book with every chapter and quest, quest progress reaches the player, new
     chunks generate and draw in all four dimensions; the registry dump of this game is compared with the last release
     (no item, block, mob, ... gone) and every id the quest book names must exist; no unknown ERROR in the log.
   - crafting: 2x2 grid by mouse, crafting table, Graveyard staffs and burnt wood, every log, plank pair and crafting
     recipe of the pack.
   - cooking: Cooking for Blockheads cooking table.  - crates: Quest Icons loot crates (no opening gives nothing).
   - keys: a new installation (no options.txt): every key migration of the pack ran (Quest Icons, "key_migrations" in
     pack_options.json), the keys it moves are in place (also in options.txt), and no key got a second binding that it
     did not have in the last release. Then an update: the game starts with the last release's options.txt; bindings no
     migration touches keep their key, the moved ones are in place, no new double binding.
     The same two starts check the multiplayer list (Quest Icons "default_servers"): the pack's servers are listed once
     where the pack wants them, and on the update the player's own servers (the last release's list plus two of their
     own, written as servers.dat before the start) are all still there in their order.
4. Server pack (offline mode, port 25598):
   - start 1: creates its world (boot log without unknown ERROR) with a probe data pack (one function for every block
     and item of the test client's registry): the server knows all of them but those continuity_allow.json lists as
     client_only (the test client runs in Fabric's development environment, where the RPG series registers more);
     unknown ids stay out of the canary;
   - start 2 on that world: the pack's data pack is active, the whole quest book loads, Chunky generates new land in
     the overworld, the Nether, the End and the Endless Sea without unknown errors, the commands of
     server_commands.json are there or off (homes and teleports on, survival shortcuts off), and the canary is built (one of
     every block, every item in chests) and saved: the world becomes this release's canary (with quests marked done);
   - start 3 on the last release's canary world: it loads, no block and no item of the canary is gone (blocks that
     were already air in the last release's own save do not count: plants without soil, falling blocks, leaves and
     half beds break while the canary is built; continuity.canary_saved_air reads them from its region files), and the test
     client joins it (same blocks and items as the server, the server sends the whole quest book, J opens it, the
     quests done there are still done) and crafts there. Without a last release the client joins start 2's world.
5. OUT/report.md and OUT/report.json; exit code 1 if any check failed. OUT/baseline holds this release's baseline
   (release.json, registry.json.gz, canary.tar.gz, keys.json, options.txt, the journals of Quest Icons) for --promote.

Needs Java 25, Xvfb and Mesa EGL (see README). One game JVM at a time: the script holds the lock file (--lock,
default $SP/ref/build.lock) for the whole run. A full run takes about 50 minutes.
"""
import argparse, atexit, fcntl, gzip, json, os, re, shutil, signal, subprocess, sys, tarfile, time, zipfile


def read_json(path):
    with open(path, encoding='utf-8') as f:
        return json.load(f)


def read_text(path):
    with open(path, encoding='utf-8', errors='replace') as f:
        return f.read()


HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import continuity  # noqa: E402

REPO = os.path.dirname(os.path.dirname(HERE))
RUN = os.path.join(HERE, 'build', 'run', 'client')
JAVA = os.environ.get('JAVA_HOME', '') + '/bin/java' if os.environ.get('JAVA_HOME') else None
USER = 'DcTester'
USER_UUID = '1e8593f6-fe5a-3a33-8619-c997be992168'   # offline UUID of DcTester
PORT = 25598
# The author's own mods are not in pack/mods.json: CurseForge project id -> mod id.
OWN = {690531: 'questsicons', 1010922: 'raft', 1758309: 'tamacraft'}
# Not copied into the test client: the dev run brings Fabric API itself, and Neruina stays out of the test game.
DEV_RUN = ('fabric-api', 'neruina')
# Where the baselines of the released versions live (one folder per version, see --promote).
BASELINES = os.environ.get('DC_BASELINES', '/home/user/Archive/research/dreamcraft-releases')
SERVER_COMMANDS = os.path.join(HERE, 'server_commands.json')
CHUNKY = (('minecraft:overworld', 192), ('minecraft:the_nether', 160), ('minecraft:the_end', 160), ('raft:raftdim', 160))
KNOWN = read_json(os.path.join(HERE, 'known_errors.json'))['errors']


def java():
    """A Java 25 for the server: JAVA_HOME only if it is a 25 (in the container it is a 21), else /opt/jdk25."""
    if JAVA and os.path.exists(JAVA):
        version = subprocess.run([JAVA, '-version'], capture_output=True, text=True).stderr
        if '"25' in version:
            return JAVA
    import glob
    found = sorted(glob.glob('/opt/jdk25/jdk-25*/bin/java'))
    return found[-1] if found else 'java'


def mod_env(path):
    try:
        f = json.loads(zipfile.ZipFile(path).read('fabric.mod.json').decode('utf-8', 'replace'), strict=False)
        return f.get('id'), f.get('environment', '*')
    except Exception:
        return None, '*'


def mod_version(path):
    try:
        f = json.loads(zipfile.ZipFile(path).read('fabric.mod.json').decode('utf-8', 'replace'), strict=False)
        return f.get('id'), str(f.get('version', ''))
    except Exception:
        return None, ''


def version_key(v):
    return tuple(int(x) for x in re.findall(r'\d+', v or ''))


def errors(text):
    """(known ERROR lines, unknown ERROR lines) of a log."""
    known, new = [], []
    for line in text.splitlines():
        if '/ERROR]' not in line:
            continue
        (known if any(re.search(p, line) for p, _ in KNOWN) else new).append(line.strip())
    return known, new


def error_check(group, what, text):
    known, new = errors(text)
    return {'group': group, 'check': f'no unknown ERROR in the {what}', 'ok': not new,
            'details': f'{len(known)} known' + (f', unknown: ' + ' | '.join(e[:160] for e in new[:4]) if new else '')}


def prepare_client(jars, client_zip, log, mods_json=None):
    """A clean run dir: one jar from DIR for every mod in the candidate zip's manifest (client side), and the zip's
    overrides. pack/mods.json (or mods_json, for the client of an older version) names the jar of each project; the
    author's own mods (OWN) are not in it and are found in DIR by their mod id, so DIR must hold exactly one jar of each,
    the version that goes out."""
    z = zipfile.ZipFile(client_zip)
    manifest = json.loads(z.read('manifest.json'))
    mods = read_json(mods_json or os.path.join(REPO, 'pack', 'mods.json'))
    mods = mods if isinstance(mods, list) else mods.get('mods', mods)
    by_project = {m['projectID']: m for m in mods}
    have = sorted(f for f in os.listdir(jars) if f.endswith('.jar'))
    ids = {f: mod_env(os.path.join(jars, f)) for f in have}
    os.makedirs(os.path.join(RUN, 'mods'), exist_ok=True)
    for f in os.listdir(os.path.join(RUN, 'mods')):
        os.remove(os.path.join(RUN, 'mods', f))
    copied, missing, own = 0, [], []
    for entry in manifest['files']:
        pid = entry['projectID']
        if pid in OWN:
            hits = [f for f in have if ids[f][0] == OWN[pid]]
            if len(hits) != 1:
                missing.append(f'{OWN[pid]}: {len(hits)} jars in {jars}')
                continue
            f = hits[0]
            own.append(f)
        else:
            m = by_project.get(pid)
            if not m:
                missing.append(f'project {pid} is not in pack/mods.json')
                continue
            if m.get('fileID') != entry['fileID']:
                missing.append(f"{m['file']}: pack/mods.json has file {m.get('fileID')}, the zip {entry['fileID']}")
                continue
            f = m['file']
            if not f.endswith('.jar') or m.get('env') == 'server' or m.get('modid') in DEV_RUN:
                continue   # shader packs, server-only mods, mods the dev run brings or leaves out
            if f not in ids:
                missing.append(f)
                continue
        mid, env = ids[f]
        if mid in DEV_RUN or env == 'server':
            continue
        shutil.copy(os.path.join(jars, f), os.path.join(RUN, 'mods', f))
        copied += 1
    for sub in ('config', 'wover-packs'):
        if os.path.isdir(os.path.join(RUN, sub)):
            shutil.rmtree(os.path.join(RUN, sub))
    n = 0
    for name in z.namelist():
        if name.startswith('overrides/') and not name.endswith('/'):
            out = os.path.join(RUN, name[len('overrides/'):])
            os.makedirs(os.path.dirname(out), exist_ok=True)
            open(out, 'wb').write(z.read(name))
            n += 1
    log(f'client: {copied} jars ({len(manifest["files"])} manifest files), {n} override files, own mods: {own}, '
        f'missing jars: {missing}')
    return missing


LANG_FILE = re.compile(r'^assets/[^/]+/lang/([a-z]{2,3}_[a-z0-9]{2,4})\.json$')


def lang_problem(raw):
    """Why Minecraft 26.3 would stop loading a whole language because of this lang file, or None. The game reads it
    with Gson in lenient mode (comments, trailing commas, raw control characters are fine); the root must be an object
    of texts; ClientLanguage only catches IOException, so a syntax error, a value that is no text or an empty file ends
    the reload of the language."""
    if not raw.strip():
        return 'empty file'
    text = raw.decode('utf-8', 'replace').lstrip('\ufeff')
    try:
        obj = json.loads(text, strict=False)
    except ValueError:
        t = re.sub(r'(?m)^\s*//.*$', '', text)
        t = re.sub(r'/\*.*?\*/', '', t, flags=re.S)
        t = re.sub(r',(\s*[}\]])', r'\1', t)
        try:
            obj = json.loads(t, strict=False)
        except ValueError as e:
            return f'not JSON ({str(e)[:60]})'
    if not isinstance(obj, dict):
        return f'not an object ({type(obj).__name__})'
    bad = [k for k, v in obj.items() if isinstance(v, (dict, list)) or v is None]
    return f'{len(bad)} values are not texts, first {bad[0]}' if bad else None


def language_checks(mods_dir, client_zip):
    """One broken lang file of one mod stops the whole language in 26.3 (player report 19.12.2026: Korean showed raw
    keys; Chalk 3.2.0's ko_kr.json lacks a comma, Debugify 26.3.0.0's vi_vn.json too). PASS when no file is broken, or
    when Quest Icons' pack fix lang_skip_broken_files is switched on (the broken files are listed as skipped)."""
    broken = []
    for f in sorted(os.listdir(mods_dir)):
        if not f.endswith('.jar'):
            continue
        try:
            z = zipfile.ZipFile(os.path.join(mods_dir, f))
        except zipfile.BadZipFile:
            continue
        for n in z.namelist():
            m = LANG_FILE.match(n)
            if m:
                why = lang_problem(z.read(n))
                if why:
                    broken.append(f'{m.group(1)} by {f} ({why})')
    switched = False
    try:
        po = json.loads(zipfile.ZipFile(client_zip).read('overrides/config/questsicons/pack_options.json'))
        switched = bool(po.get('pack_fixes', {}).get('lang_skip_broken_files'))
    except (KeyError, ValueError):
        pass
    return [{'check': 'every language loads (no broken lang file of a mod stops a whole language)',
             'ok': not broken or switched,
             'details': 'no broken lang file' if not broken else
                        ('the Quest Icons pack fix lang_skip_broken_files skips: ' if switched else 'would not load: ')
                        + '; '.join(broken[:10])}]


def set_props(root, props):
    p = os.path.join(root, 'server.properties')
    lines = read_text(p).splitlines() if os.path.exists(p) else []
    seen = set()
    for i, line in enumerate(lines):
        k = line.split('=', 1)[0]
        if k in props:
            lines[i] = f'{k}={props[k]}'
            seen.add(k)
    lines += [f'{k}={v}' for k, v in props.items() if k not in seen]
    open(p, 'w').write('\n'.join(lines) + '\n')


def prepare_server(server_zip, dest, log):
    if os.path.isdir(dest):
        shutil.rmtree(dest)
    os.makedirs(dest)
    zipfile.ZipFile(server_zip).extractall(dest)
    roots = [d for d in os.listdir(dest) if os.path.isdir(os.path.join(dest, d))]
    root = os.path.join(dest, roots[0]) if len(roots) == 1 else dest
    open(os.path.join(root, 'eula.txt'), 'w').write('eula=true\n')
    set_props(root, {'online-mode': 'false', 'server-port': str(PORT), 'query.port': str(PORT),
                     'level-name': 'releasecheck', 'level-seed': 'dreamcraft', 'white-list': 'false',
                     'spawn-protection': '0', 'view-distance': '6', 'simulation-distance': '6', 'enable-rcon': 'false',
                     'pause-when-empty-seconds': '0'})
    json.dump([{'uuid': USER_UUID, 'name': USER, 'level': 4, 'bypassesPlayerLimit': False}],
              open(os.path.join(root, 'ops.json'), 'w'))
    log(f'server: unpacked to {root}')
    return root


class Server:
    def __init__(self, root):
        self.root, self.proc, self.out = root, None, os.path.join(root, 'release_check_server.log')

    def start(self, xmx='4G'):
        launcher = 'fabric-server-launch.jar' if os.path.exists(os.path.join(self.root, 'fabric-server-launch.jar')) \
            else next(f for f in os.listdir(self.root) if f.endswith('.jar'))
        self.proc = subprocess.Popen([java(), f'-Xmx{xmx}', '-jar', launcher, 'nogui'], cwd=self.root,
                                     stdin=subprocess.PIPE, stdout=open(self.out, 'w'), stderr=subprocess.STDOUT,
                                     start_new_session=True)
        # the server runs in its own session: stop it even when this script dies (V1.7.1 rejoin run, 18.12.2026: a
        # crash of the script left the server running, and the next run could not bind the port)
        atexit.register(self.stop)

    def text(self):
        return read_text(self.out) if os.path.exists(self.out) else ''

    def alive(self):
        return self.proc is not None and self.proc.poll() is None

    def wait(self, pattern, timeout=900, since=0):
        """Waits for a text (or a compiled regex) in the log after position since; returns the match or None."""
        t0 = time.time()
        while time.time() - t0 < timeout:
            text = self.text()[since:]
            m = pattern.search(text) if hasattr(pattern, 'search') else (pattern if pattern in text else None)
            if m:
                return m
            if not self.alive():
                return None
            time.sleep(2)
        return None

    def command(self, line):
        self.proc.stdin.write(line.encode() + b'\n')
        self.proc.stdin.flush()

    def ask(self, line, pattern, timeout=60):
        """Sends a command and waits for its answer in the log."""
        mark = len(self.text())
        self.command(line)
        return self.wait(pattern, timeout, mark)

    def stop(self):
        if not self.proc or self.proc.poll() is not None:
            return
        try:
            self.command('stop')
            self.proc.wait(240)
        except Exception:
            os.killpg(self.proc.pid, signal.SIGTERM)


def scene(name, out, args, log):
    """One test game; returns its log text."""
    env = dict(os.environ, DC_OUT=out)
    if any(x.startswith('-Pserver=') for x in args):
        # the test server runs beside this client: both in one memory cgroup, 5G + 5G got the client OOM-killed (V1.7.0)
        env['DC_XMX'] = '4G'
    t0 = time.time()
    subprocess.run(['sh', os.path.join(HERE, 'dcrun.sh'), name] + args, cwd=HERE, env=env)
    # The game log; the gradle output (NAME.log) repeats it and is only read when the game wrote no log at all.
    text = ''
    for f in (f'{name}.latest.log', f'{name}.log'):
        p = os.path.join(out, f)
        if os.path.exists(p):
            text = read_text(p)
            break
    log(f'{name}: {int(time.time() - t0)} s')
    return text


def parse(tag, text):
    """[tag] CHECK name PASS|FAIL: details  and  [tag] RESULT ..."""
    checks = []
    for m in re.finditer(r'\[' + tag + r'\] CHECK (.+?) (PASS|FAIL): ?(.*)', text):
        checks.append({'check': m.group(1), 'ok': m.group(2) == 'PASS', 'details': m.group(3)[:400]})
    return checks


def find_baseline(version):
    """The newest released version before this one that has a baseline folder."""
    if not os.path.isdir(BASELINES):
        return None
    best = None
    for d in os.listdir(BASELINES):
        p = os.path.join(BASELINES, d)
        if os.path.exists(os.path.join(p, 'release.json')) and version_key(d) < version_key(version):
            if best is None or version_key(d) > version_key(os.path.basename(best)):
                best = p
    return best


def chunky(srv, dim, radius):
    """Pre-generates new land in one dimension; returns (finished, details, log slice)."""
    mark = len(srv.text())
    t0 = time.time()
    for c in (f'chunky world {dim}', 'chunky center 0 0', f'chunky radius {radius}', 'chunky start'):
        srv.command(c)
        time.sleep(1)
    m = srv.wait(re.compile(r'Task finished for ' + re.escape(dim) + r'[^\n]*'), 900, mark)
    part = srv.text()[mark:]
    done = re.search(r'Processed: ([\d,]+) chunks', m.group(0)) if m else None
    return bool(m), (f"{done.group(1) if done else '?'} chunks in {int(time.time() - t0)} s" if m
                     else f'not finished after {int(time.time() - t0)} s, server alive: {srv.alive()}'), part


def canary_load_area(srv, manifest, tag):
    """Forceloads the canary area and waits until both corners are loaded."""
    for c in continuity.forceload_commands(manifest['area']):
        srv.command(c)
    for probe in ('probe', 'probe2'):
        x, y, z = manifest[probe]
        ok = False
        for i in range(60):
            if srv.ask(f'execute if loaded {x} {y} {z} run say CANARY-LOADED-{tag}-{probe}-{i}',
                       f'CANARY-LOADED-{tag}-{probe}-{i}', 5):
                ok = True
                break
        if not ok:
            return False
    return True


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--client-zip')
    ap.add_argument('--server-zip')
    ap.add_argument('--jars', help='folder with the client jars of the pack (not the run dir)')
    ap.add_argument('--out', default=os.path.join(os.environ.get('SP', '/tmp'), 'release_check'))
    ap.add_argument('--only', default='static,world,crafting,cooking,crates,keys,rejoin,server')
    ap.add_argument('--baseline', help=f'baseline folder of the last release (default: the newest in {BASELINES})')
    ap.add_argument('--no-baseline', action='store_true', help='check without a last release (first run)')
    ap.add_argument('--lock', default=os.path.join(os.environ.get('SP', '/tmp'), 'ref', 'build.lock'))
    ap.add_argument('--promote', metavar='OUT', help='copy OUT/baseline into the baselines as the released version')
    a = ap.parse_args()
    if a.promote:
        return promote(a.promote)
    if not (a.client_zip and a.server_zip and a.jars):
        ap.error('--client-zip, --server-zip and --jars are needed')
    if os.path.abspath(a.jars) == os.path.abspath(os.path.join(RUN, 'mods')):
        sys.exit('--jars must not be the run dir: it is emptied first')
    only = set(a.only.split(','))
    os.makedirs(a.out, exist_ok=True)
    base_out = os.path.join(a.out, 'baseline')
    os.makedirs(base_out, exist_ok=True)
    lines, results, info = [], [], []

    def log(s):
        s = time.strftime('%H:%M:%S ') + s
        print(s, flush=True)
        lines.append(s)

    def add(group, checks, missing_ok=False):
        if not checks and not missing_ok:
            checks = [{'check': 'scene ran and reported', 'ok': False, 'details': 'no CHECK lines in the log'}]
        for c in checks:
            c['group'] = group if group else c.get('group', '')
            results.append(c)
            log(f"{c['group']}: {'PASS' if c['ok'] else 'FAIL'} {c['check']} - {c['details'][:160]}")

    # ------------------------------------------------------------ 1. release files and continuity (no game)
    facts = continuity.facts(a.client_zip, a.server_zip, os.path.join(REPO, 'pack', 'mods.json'))
    version = facts['version']
    json.dump(facts, open(os.path.join(base_out, 'release.json'), 'w'), indent=1)
    base = None if a.no_baseline else (a.baseline or find_baseline(version))
    prev = read_json(os.path.join(base, 'release.json')) if base else None
    log(f'{version}: last release {prev["version"] if prev else "none"} ({base})')
    if 'static' in only:
        checks, inf = continuity.static_checks(facts, prev)
        add(None, checks)
        info.extend(inf)
        if not prev and not a.no_baseline:
            add('continuity', [{'check': 'the last release is known', 'ok': False,
                                'details': f'no baseline in {BASELINES}; first run: --no-baseline'}])
    qexpect = f"{facts['quests']['count']['chapters']},{facts['quests']['count']['quests']}"

    os.makedirs(os.path.dirname(a.lock), exist_ok=True)
    lock = open(a.lock, 'w')
    log(f'waiting for the lock {a.lock}')
    fcntl.flock(lock, fcntl.LOCK_EX)
    log('lock taken')

    # ------------------------------------------------------------ 2. test client
    missing = prepare_client(a.jars, a.client_zip, log)
    if missing:
        add('setup', [{'check': 'all pack jars present', 'ok': False, 'details': str(missing)}])
    client_mods = dict(mod_version(os.path.join(RUN, 'mods', f)) for f in os.listdir(os.path.join(RUN, 'mods')))
    differ = [f"{m}: client {v}, server {facts['server']['mods'][m]['version']}" for m, v in sorted(client_mods.items())
              if m in facts['server']['mods'] and facts['server']['mods'][m]['version'] != v]
    shared = sum(1 for m in client_mods if m in facts['server']['mods'])
    add('release files', [{'check': 'client and server pack have the same version of every shared mod', 'ok': not differ,
                           'details': f'{shared} shared mods' + (f'; different: {"; ".join(differ[:8])}' if differ else '')}])
    own = re.search(r'^fabric_version=(\S+)', open(os.path.join(HERE, 'gradle.properties')).read(), re.M).group(1)
    packs = next((mod_version(os.path.join(a.jars, f))[1] for f in sorted(os.listdir(a.jars)) if f.startswith('fabric-api')), None)
    add('release files', [{'check': 'the test client runs the Fabric API of the pack', 'ok': own == packs,
                           'details': f'test client {own} (fabric_version in gradle.properties), pack {packs}'}])
    add('release files', language_checks(os.path.join(RUN, 'mods'), a.client_zip))
    user = ['-Puser=' + USER, '-Pnodev']

    # ------------------------------------------------------------ 3. singleplayer
    reg = None
    if 'world' in only:
        dump = os.path.join(a.out, 'regdump.json')
        if os.path.exists(dump):
            os.remove(dump)
        text = scene('rc_world', a.out, ['-Pscene=world', f'-Pdump={dump}', f'-Pqexpect={qexpect}'] + user, log)
        add('new world (singleplayer)', parse('world', text))
        add('new world (singleplayer)', [error_check('new world (singleplayer)', 'singleplayer log', text)])
        if os.path.exists(dump):
            reg = read_json(dump)
            with gzip.open(os.path.join(base_out, 'registry.json.gz'), 'wt') as f:
                json.dump(reg, f)
            add(None, [continuity.quest_refs(facts['quests'], reg)])
            prev_reg_path = os.path.join(base, 'registry.json.gz') if base else None
            if prev_reg_path and os.path.exists(prev_reg_path):
                with gzip.open(prev_reg_path, 'rt') as f:
                    checks, inf = continuity.registry_checks(json.load(f), reg, prev['version'])
                add(None, checks)
                info.extend(inf)
            elif prev:
                add('registries', [{'check': f'registries of {prev["version"]} known', 'ok': False,
                                    'details': f'no registry.json.gz in {base}'}])
        else:
            add('registries', [{'check': 'registry dump written', 'ok': False, 'details': 'no regdump.json'}])
    elif os.path.exists(os.path.join(a.out, 'regdump.json')):
        reg = read_json(os.path.join(a.out, 'regdump.json'))   # from an earlier world run into the same OUT
        log('registries: regdump.json of an earlier run in OUT')
    if 'crafting' in only:
        add('singleplayer crafting', parse('craft', scene('rc_crafting', a.out, ['-Pscene=crafting'] + user, log)))
    if 'cooking' in only:
        text = scene('rc_cooking', a.out, ['-Pscene=cooking'] + user, log)
        m = re.search(r'\[cooking\] RESULT (PASS|FAIL):? ?(.*)', text)
        add('cooking table', [{'check': 'Cooking for Blockheads cooking table', 'ok': bool(m and m.group(1) == 'PASS'),
                               'details': m.group(2) if m else 'no RESULT line'}])
    if 'rejoin' in only:
        # leave the world and join it again, twice and after a trip (player report 18.12.2026: fell through the world)
        add('rejoin (singleplayer)', parse('rejoin', scene('rc_rejoin', a.out, ['-Pscene=rejoin'] + user, log)))
    if 'crates' in only:
        text = scene('rc_crates', a.out, ['-Pscene=crates'] + user, log)
        found = re.findall(r'\[crates\] RESULT (.*?): (\d+) of (\d+) openings gave nothing', text)
        add('loot crates', [{'check': f'crates: {what}', 'ok': lost == '0' and total != '0',
                             'details': f'{lost} of {total} openings gave nothing'} for what, lost, total in found])

    if 'keys' in only:
        keys_phase(a, base, prev, base_out, user, add, log, info)

    # ------------------------------------------------------------ 4. server pack
    if {'server', 'update', 'update_world'} & only:
        server_phase(a, facts, prev, base, reg, user, qexpect, add, log)

    failed = [r for r in results if not r['ok']]
    json.dump({'version': version, 'last_release': prev['version'] if prev else None, 'client_zip': a.client_zip,
               'server_zip': a.server_zip, 'checks': results, 'info': info, 'failed': len(failed)},
              open(os.path.join(a.out, 'report.json'), 'w'), indent=1)
    with open(os.path.join(a.out, 'report.md'), 'w') as f:
        f.write(f'# Release check {version}\n\n- Client: `{os.path.basename(a.client_zip)}`\n'
                f'- Server: `{os.path.basename(a.server_zip)}`\n- Compared with: {prev["version"] if prev else "-"}\n'
                f'- Result: **{"PASS" if not failed else f"FAIL ({len(failed)} of {len(results)})"}**\n\n'
                '| Group | Check | Result | Details |\n| --- | --- | --- | --- |\n')
        for r in results:
            f.write(f"| {r['group']} | {r['check']} | {'PASS' if r['ok'] else '**FAIL**'} | "
                    f"{r['details'].replace('|', '/')[:240]} |\n")
        if info:
            f.write('\n## Changes since the last release\n\n' + '\n'.join(f'- {i}' for i in info) + '\n')
        f.write('\n## Log\n\n```\n' + '\n'.join(lines) + '\n```\n')
    log(f'report: {os.path.join(a.out, "report.md")} - {len(results) - len(failed)}/{len(results)} PASS')
    return 1 if failed else 0


def keys_phase(a, base, prev, base_out, user, add, log, info):
    """Key bindings on a new installation and on an update from the last release (see the module doc, step 3)."""
    opts = os.path.join(RUN, 'options.txt')
    journal = os.path.join(RUN, 'config', 'questsicons', 'applied_key_migrations.txt')
    # Quest Icons' default servers: the multiplayer list and the journal of the servers already added
    dat = os.path.join(RUN, 'servers.dat')
    ds_journal = os.path.join(RUN, 'config', 'questsicons', 'applied_default_servers.txt')
    files = (opts, journal, dat, dat + '_old', ds_journal)
    kept = {}
    for p in files:
        if os.path.exists(p):
            with open(p, 'rb') as f:
                kept[p] = f.read()
    migrations = continuity.key_migrations(a.client_zip)
    servers = continuity.default_servers(a.client_zip)

    def ds_ids():
        if not os.path.exists(ds_journal):
            return []
        return [l.strip() for l in read_text(ds_journal).splitlines() if l.strip() and not l.startswith('#')]

    try:
        # a new installation: no options.txt, no journals, no server list (prepare_client already emptied config/)
        for p in files:
            if os.path.exists(p):
                os.remove(p)
        dump = os.path.join(a.out, 'keys_new.json')
        if os.path.exists(dump):
            os.remove(dump)
        text = scene('rc_keys_new', a.out, ['-Pscene=keys', f'-Pdump={dump}'] + user, log)
        add('key bindings', [error_check('key bindings', 'log of the new installation', text)])
        if not os.path.exists(dump):
            add('key bindings', [{'check': 'key dump written (new installation)', 'ok': False, 'details': f'no {dump}'}])
            return
        new = read_json(dump)
        prev_dump_path = os.path.join(base, 'keys.json') if base else None
        prev_dump = read_json(prev_dump_path) if prev_dump_path and os.path.exists(prev_dump_path) else None
        if prev and prev_dump is None:
            info.append(f'key bindings: no keys.json in the baseline of {prev["version"]}, no comparison')
        checks, inf = continuity.key_checks_new(new, migrations, prev_dump, prev['version'] if prev else None)
        add(None, checks)
        info.extend(inf)
        add(None, continuity.server_checks(new, servers, ds_ids()), missing_ok=not servers)   # no default servers: no checks
        # this release's options for the next release's update check
        shutil.copy(dump, os.path.join(base_out, 'keys.json'))
        if os.path.exists(opts):
            shutil.copy(opts, os.path.join(base_out, 'options.txt'))
        if os.path.exists(journal):
            shutil.copy(journal, os.path.join(base_out, 'applied_key_migrations.txt'))
        elif os.path.exists(os.path.join(base_out, 'applied_key_migrations.txt')):
            os.remove(os.path.join(base_out, 'applied_key_migrations.txt'))
        if os.path.exists(ds_journal):
            shutil.copy(ds_journal, os.path.join(base_out, 'applied_default_servers.txt'))
        elif os.path.exists(os.path.join(base_out, 'applied_default_servers.txt')):
            os.remove(os.path.join(base_out, 'applied_default_servers.txt'))

        # an update: the last release's options.txt and journal
        old_opts = os.path.join(base, 'options.txt') if base else None
        if not (old_opts and os.path.exists(old_opts)):
            if prev:
                info.append(f'key bindings: no options.txt in the baseline of {prev["version"]}, no update check')
            return
        shutil.copy(old_opts, opts)
        old_journal_path = os.path.join(base, 'applied_key_migrations.txt')
        old_journal = []
        if os.path.exists(old_journal_path):
            os.makedirs(os.path.dirname(journal), exist_ok=True)
            shutil.copy(old_journal_path, journal)
            old_journal = [l.strip() for l in read_text(old_journal_path).splitlines() if l.strip() and not l.startswith('#')]
        elif os.path.exists(journal):
            os.remove(journal)
        # the player's multiplayer list: what the last release left in it, then two servers of their own
        player = list(continuity.PLAYER_SERVERS)
        before = [(r['name'], r['ip']) for r in (prev_dump or {}).get('servers', [])]
        with open(dat, 'wb') as f:
            f.write(continuity.servers_dat(before + player))
        for p in (dat + '_old', ds_journal):
            if os.path.exists(p):
                os.remove(p)
        old_ds = os.path.join(base, 'applied_default_servers.txt')
        if os.path.exists(old_ds):
            os.makedirs(os.path.dirname(ds_journal), exist_ok=True)
            shutil.copy(old_ds, ds_journal)
        dump2 = os.path.join(a.out, 'keys_update.json')
        if os.path.exists(dump2):
            os.remove(dump2)
        text = scene('rc_keys_update', a.out, ['-Pscene=keys', f'-Pdump={dump2}'] + user, log)
        add('key bindings', [error_check('key bindings', 'log of the update', text)])
        if not os.path.exists(dump2):
            add('key bindings', [{'check': 'key dump written (update)', 'ok': False, 'details': f'no {dump2}'}])
            return
        upd = read_json(dump2)
        checks, inf = continuity.key_checks_update(upd, continuity.options_keys(old_opts), old_journal,
                                                   migrations, new, prev['version'], prev_dump)
        add(None, checks)
        info.extend(inf)
        before_pack = [b for b in before if not any(continuity.same_address(b[1], s['address']) for s in servers)]
        add(None, continuity.server_checks(upd, servers, ds_ids(), before_pack + player), missing_ok=not servers)
    finally:
        for p in files:
            if p in kept:
                os.makedirs(os.path.dirname(p), exist_ok=True)
                with open(p, 'wb') as f:
                    f.write(kept[p])
            elif os.path.exists(p):
                os.remove(p)


def command_checks(srv, facts, add):
    """server_commands.json: the commands each mod of the server pack must or must not have. The console's 'help' lists
    every command once ('/name ...'); 'help <command>' says nothing at all for a command without arguments (/back,
    /afk), so the whole list is read once, up to a marker."""
    spec = {k: v for k, v in read_json(SERVER_COMMANDS).items() if not k.startswith('_')}
    mark = len(srv.text())
    srv.command('help')
    end = srv.ask('say DC-HELP-END', 'DC-HELP-END', 60)
    roots = set(re.findall(r'(?:System chat|\]): /([^\s(\[<|]+)', srv.text()[mark:]))
    listed = bool(end) and len(roots) > 20
    for mod, want in spec.items():
        if mod not in facts['server']['mods']:
            continue
        present, absent = want.get('present', []), want.get('absent', [])
        missing = [c for c in present if c not in roots]
        there = [c for c in absent if c in roots]
        note = '' if listed else f'; the console help listed {len(roots)} commands'
        add('server commands', [
            {'check': f'{mod}: the commands players need are there', 'ok': listed and not missing,
             'details': f'/{", /".join(present)}' + (f'; missing: /{", /".join(missing)}' if missing else '') + note}])
        if absent:
            add('server commands', [
                {'check': f'{mod}: the commands that are switched off are off', 'ok': listed and not there,
                 'details': f'{len(absent)} commands' + (f'; still there: /{", /".join(there)}' if there else '') + note}])


AXOLOTL_COLOURS = {1: 'wild', 2: 'gold', 3: 'cyan', 4: 'blue'}


def axolotl_checks(srv, facts, add):
    """Axolotls saved by vanilla 26.3 keep their colour ("Variant": number). More Axolotl Variants API 2.4.0 turned
    every such axolotl pink (lucy) on load (V1.7.0, community server 18.12.2026); the Quest Icons pack fix
    axolotl_legacy_variant (switched on in pack_options.json since V1.7.1) keeps the colour.
    /summon with the old field goes through the same load code as a saved chunk."""
    if 'mavapi' not in facts['server']['mods']:
        return
    srv.ask('forceload add 0 0', re.compile(r'(?i)force load'), 30)
    got = {}
    for v, name in AXOLOTL_COLOURS.items():
        srv.ask(f'summon minecraft:axolotl {v * 2} 200 0 {{Variant:{v},NoAI:1b,NoGravity:1b,PersistenceRequired:1b,'
                f'Tags:["dc_axo","dc_axo{v}"]}}', re.compile(r'Summoned new|Unable|Invalid|Unknown'), 30)
        m = srv.ask(f'data get entity @e[type=minecraft:axolotl,tag=dc_axo{v},limit=1] variant',
                    re.compile(r'entity data: "([^"]+)"|No entity was found'), 30)
        got[name] = m.group(1) if m and m.lastindex else None
    srv.ask('kill @e[type=minecraft:axolotl,tag=dc_axo]', re.compile(r'Killed|No entity'), 30)
    srv.ask('forceload remove 0 0', re.compile(r'(?i)force load'), 30)
    bad = {k: v for k, v in got.items() if v != f'minecraft:{k}'}
    add('continuity', [{'check': 'axolotls saved before More Axolotl Variants keep their colour (old "Variant" number)',
                        'ok': not bad, 'details': ', '.join(f'{k} -> {v}' for k, v in got.items())}])


def server_phase(a, facts, prev, base, reg, user, qexpect, add, log):
    root = prepare_server(a.server_zip, os.path.join(a.out, 'server'), log)
    srv = Server(root)
    world = os.path.join(root, 'releasecheck')
    base_out = os.path.join(a.out, 'baseline')
    prev_canary = os.path.join(base, 'canary.tar.gz') if base else None
    have_prev_canary = bool(prev_canary and os.path.exists(prev_canary))

    def boot(check, level, save_as):
        set_props(root, {'level-name': level})
        srv.start()
        up = bool(srv.wait('Done (', 900))
        # the probe's functions with ids the server does not know fail on purpose (continuity.canary_probe)
        text = '\n'.join(line for line in srv.text().splitlines() if not continuity.PROBE_LINE.search(line))
        known, new = errors(text)
        add('server', [{'check': check, 'ok': up, 'details': f'{len(known) + len(new)} ERROR lines in the boot log'}])
        add('server', [error_check('server', f'boot log ({save_as})', text)])
        return up

    def stop(save_as):
        srv.stop()
        shutil.copy(srv.out, os.path.join(a.out, f'server_{save_as}.log'))

    groups = set(a.only.split(','))
    full = 'server' in groups      # otherwise only start 3 (groups update and update_world)
    if not full:
        reg = None
    # start 1: a new world, with the probe: which blocks and items of the registry dump does the server know?
    probe = continuity.canary_probe(world, reg) if reg else None
    up, boot_log = True, ''
    if full:
        up = boot('server pack starts and creates its world', 'releasecheck', '1_new_world')
        boot_log = srv.text()
        stop('1_new_world')
    shutil.rmtree(os.path.join(world, 'datapacks', continuity.PROBE), ignore_errors=True)
    manifest = None
    if up and reg:
        unknown = continuity.canary_unknown(boot_log, probe)
        allowed = continuity.load_allow().get('client_only', {})
        unexplained = [u for u in unknown if u not in allowed]
        ran = continuity.PROBE_CONTROL in boot_log
        add('continuity', [{
            'check': 'the server knows every block and item of the test client (but those in continuity_allow.json '
                     'client_only)', 'ok': ran and not unexplained,
            'details': (f'{len(probe)} ids probed, {len(unknown)} unknown to the server, {len(unknown) - len(unexplained)}'
                        ' of them allowed' if ran else 'the probe did not load (its control id was not reported)')
                       + (f"; not allowed: {', '.join(unexplained[:12])}" + (' ...' if len(unexplained) > 12 else '')
                          if unexplained else '')}])
        manifest = continuity.canary_datapack(world, reg, facts['version'], skip=unknown)
        log(f"canary: {manifest['blocks']} blocks, {manifest['items']} items in {manifest['chests']} chests"
            f" ({len(unknown)} ids left out: unknown to the server)")
    # start 2: the same world again
    if up and full:
        up = boot('server starts again on its world', 'releasecheck', '2_restart')
    if up and full:
        m = srv.ask('datapack list enabled', re.compile(r'enabled: ([^\n]*)'), 30)
        enabled = m.group(1) if m else ''
        add('server', [{'check': "the pack's data pack is active", 'ok': 'dreamcraft' in enabled.lower(),
                        'details': enabled[-300:] if m else 'no answer to /datapack list enabled'}])
        command_checks(srv, facts, add)
        axolotl_checks(srv, facts, add)
        q = re.search(r"Loaded quest book '.*?': (\d+) chapters, (\d+) quests", srv.text())
        add('server', [{'check': 'the server loads the whole quest book',
                        'ok': bool(q) and f'{q.group(1)},{q.group(2)}' == qexpect,
                        'details': (f'{q.group(1)} chapters, {q.group(2)} quests' if q else 'no "Loaded quest book" line')
                                   + f' (release files: {qexpect.replace(",", " chapters, ")} quests)'}])
        for dim, radius in CHUNKY:
            done, details, part = chunky(srv, dim, radius)
            known, new = errors(part)
            add('chunk generation (server)', [{'check': f'Chunky generates new land in {dim}', 'ok': done and not new,
                                               'details': details + f', {len(known)} known errors'
                                               + (f", unknown: {' | '.join(e[:140] for e in new[:3])}" if new else '')}])
        if manifest:
            ok_pack = 'dc_canary' in enabled
            loaded = ok_pack and canary_load_area(srv, manifest, 'build')
            srv.command('tick freeze')
            m = srv.ask('function dc_canary:build', re.compile(r'CANARY-BUILT ([^\n]*)|Unknown function[^\n]*'), 600) \
                if loaded else None
            built = bool(m and m.group(0).startswith('CANARY-BUILT'))
            add('continuity', [{'check': 'the canary of this release is built (for the next release check)', 'ok': built,
                                'details': (m.group(0)[:200] if m else 'canary pack not active' if not ok_pack
                                            else 'canary area not loaded' if not loaded else 'no answer')}])
            srv.command('tick unfreeze')
            srv.ask('save-all flush', 'Saved the game', 300)
        if not have_prev_canary:
            add('server crafting', parse('craft', scene('rc_crafting_server', a.out,
                                                         ['-Pscene=crafting', f'-Pserver=127.0.0.1:{PORT}',
                                                          f'-Pqexpect={qexpect}'] + user, log)))
            if {'rejoin', 'rejoin_server'} & set(a.only.split(',')):
                add('rejoin (server)', parse('rejoin', scene('rc_rejoin_server', a.out,
                                                             ['-Pscene=rejoin', f'-Pserver=127.0.0.1:{PORT}'] + user, log)))
    if full:
        stop('2_restart')
    if up and manifest and os.path.exists(os.path.join(world, 'level.dat')):
        done = canary_quests(facts)
        continuity.plant_quest_progress(world, USER, USER_UUID, done)
        manifest['quests_done'] = sorted(done)
        json.dump(manifest, open(os.path.join(world, 'dc_canary.json'), 'w'), indent=1)
        size = continuity.pack_world(world, os.path.join(base_out, 'canary.tar.gz'),
                                     continuity.region_files(manifest['area']))
        log(f'canary world of {facts["version"]}: {size // 1024} KB, {len(done)} quests marked done')

    # start 3: the last release's canary world on this version
    if have_prev_canary and up:
        dest = os.path.join(root, 'lastrelease')
        if os.path.isdir(dest):
            shutil.rmtree(dest)
        with tarfile.open(prev_canary) as t:
            top = t.getnames()[0].split('/')[0]
            t.extractall(root, filter='data')
        os.rename(os.path.join(root, top), dest)
        continuity.forget_forced_chunks(dest)   # nothing of the canary loads before the freeze below
        pman = read_json(os.path.join(dest, 'dc_canary.json'))
        # blocks that broke while the last release built its canary (plants without soil, falling blocks, leaves) were
        # already air in its save: read from the region files, they do not count against this release
        before = continuity.canary_saved_air(dest)
        if before is None:
            log(f"canary: could not read the saved blocks of {prev['version']}'s canary, every block is checked")
        before = before or set()
        up3 = boot(f"the world of {prev['version']} loads in {facts['version']}", 'lastrelease', '3_last_release')
        if up3:
            srv.command('tick freeze')
            loaded = canary_load_area(srv, pman, 'check')
            mark = len(srv.text())
            m = srv.ask('function dc_canary:check', re.compile(r'CANARY-CHECKED|Unknown function[^\n]*'), 600) if loaded else None
            part = srv.text()[mark:]
            lost_blocks = [b for b in re.findall(r'CANARY-LOST block (\S+)', part) if b not in before]
            lost_items = re.findall(r'CANARY-LOST item (\S+)', part)
            checked = bool(m and m.group(0) == 'CANARY-CHECKED')
            note = '' if checked else (m.group(0)[:160] if m else 'canary area not loaded' if not loaded else 'no answer')
            def gone(n, what, lost):
                return note or f'{n} {what}' + (f'; gone: {", ".join(lost[:12])}' + (f' (+{len(lost) - 12})' if len(lost) > 12 else '')
                                               if lost else '')
            add('continuity', [
                {'check': f"every block of {prev['version']}'s canary is still there", 'ok': checked and not lost_blocks,
                 'details': gone(pman['blocks'] - len(before), 'blocks', lost_blocks)
                 + (f" ({len(before)} more were already air in {prev['version']}'s own save: not checked)" if before else '')},
                {'check': f"every item in {prev['version']}'s canary chests is still there", 'ok': checked and not lost_items,
                 'details': gone(pman['items'], 'items', lost_items)}])
            srv.command('tick unfreeze')
            if {'server', 'update'} & groups:
                add('server crafting', parse('craft', scene('rc_crafting_server', a.out,
                                                             ['-Pscene=crafting', f'-Pserver=127.0.0.1:{PORT}',
                                                              f'-Pqexpect={qexpect}',
                                                              '-Pqkept=' + ','.join(pman.get('quests_done', []))] + user, log)))
            if {'rejoin', 'rejoin_server'} & set(a.only.split(',')):
                # on the last release's world: an existing world, as on a real server after an update
                add('rejoin (server)', parse('rejoin', scene('rc_rejoin_server', a.out,
                                                             ['-Pscene=rejoin', f'-Pserver=127.0.0.1:{PORT}'] + user, log)))
        stop('3_last_release')
        set_props(root, {'level-name': 'releasecheck'})


def canary_quests(facts):
    """The first quest of every chapter, with its tasks and rewards: marked done in the canary world."""
    first = {}
    for qid, what in facts['quests']['quests'].items():
        first.setdefault(what.split(':', 1)[0], qid)
    tasks, rewards = {}, {}
    for t, q in facts['quests']['tasks'].items():
        tasks.setdefault(q, []).append(t)
    for r, q in facts['quests']['rewards'].items():
        rewards.setdefault(q, []).append(r)
    return {q: (tasks.get(q, []), rewards.get(q, [])) for q in first.values()}


def promote(out):
    """After the upload: OUT/baseline becomes the baseline of the released version (BASELINES/<version>)."""
    src = os.path.join(out, 'baseline')
    facts = read_json(os.path.join(src, 'release.json'))
    report = read_json(os.path.join(out, 'report.json'))
    if report.get('failed'):
        sys.exit(f"{out}: the release check failed ({report['failed']} checks), nothing promoted")
    dest = os.path.join(BASELINES, facts['version'])
    os.makedirs(dest, exist_ok=True)
    for f in ('release.json', 'registry.json.gz', 'canary.tar.gz', 'keys.json', 'options.txt', 'applied_key_migrations.txt',
              'applied_default_servers.txt'):
        if os.path.exists(os.path.join(src, f)):
            shutil.copy(os.path.join(src, f), os.path.join(dest, f))
    shutil.copy(os.path.join(out, 'report.md'), os.path.join(dest, 'report.md'))
    print(f'baseline of {facts["version"]}: {dest} ({", ".join(sorted(os.listdir(dest)))})')
    return 0


if __name__ == '__main__':
    sys.exit(main())
