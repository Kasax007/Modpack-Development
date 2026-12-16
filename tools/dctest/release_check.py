"""release_check.py - the Dreamcraft release check. Run it on the finished zips before every upload.

    python3 tools/dctest/release_check.py --client-zip C.zip --server-zip S.zip --jars DIR [--out DIR]
                                          [--only crafting,cooking,crates,server] [--lock FILE]

1. Builds a clean test client: the overrides of the candidate client zip plus, for every mod in its manifest, the
   client jar from DIR (named in pack/mods.json; the author's own mods by mod id, see OWN; Fabric API comes from the
   dev run, server-only jars stay out). A jar that is missing or older than the manifest fails the check.
2. Singleplayer scenes, one game each:
   - crafting: 2x2 grid by mouse (log -> planks, planks -> sticks, crafting table, shift-click), crafting table
     (3x3 planks and a wooden pickaxe), Graveyard bone staff and burnt wood, and a server-side sweep: every log, every
     plank pair, every crafting recipe of the pack must give its result.
   - cooking: Cooking for Blockheads cooking table (recipes shown, bread cooked from the fridge).
   - crates: Quest Icons loot crates (no opening may give nothing).
3. Server: unpacks the candidate server pack, starts it (offline mode, port 25598) so it creates its world, checks
   the boot log, restarts it on that world and checks that the pack's data pack is active, joins it with the test
   client and runs the crafting scene there (the join also checks that client and server have the same blocks and
   items).
4. Writes OUT/report.md and OUT/report.json. Exit code 1 if any check failed.

Needs Java 25, Xvfb and Mesa EGL (see README). One game JVM at a time: the script holds the lock file (--lock,
default $SP/ref/build.lock) for the whole run. A full run takes about 35 minutes.
"""
import argparse, fcntl, json, os, re, shutil, signal, subprocess, sys, time, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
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


def prepare_client(jars, client_zip, log):
    """A clean run dir: one jar from DIR for every mod in the candidate zip's manifest (client side), and the zip's
    overrides. pack/mods.json names the jar of each project; the author's own mods (OWN) are not in it and are found
    in DIR by their mod id, so DIR must hold exactly one jar of each, the version that goes out."""
    z = zipfile.ZipFile(client_zip)
    manifest = json.loads(z.read('manifest.json'))
    mods = json.load(open(os.path.join(REPO, 'pack', 'mods.json')))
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


def prepare_server(server_zip, dest, log):
    if os.path.isdir(dest):
        shutil.rmtree(dest)
    os.makedirs(dest)
    zipfile.ZipFile(server_zip).extractall(dest)
    roots = [d for d in os.listdir(dest) if os.path.isdir(os.path.join(dest, d))]
    root = os.path.join(dest, roots[0]) if len(roots) == 1 else dest
    open(os.path.join(root, 'eula.txt'), 'w').write('eula=true\n')
    props = {'online-mode': 'false', 'server-port': str(PORT), 'query.port': str(PORT), 'level-name': 'releasecheck',
             'level-seed': 'dreamcraft', 'white-list': 'false', 'spawn-protection': '0', 'view-distance': '6',
             'simulation-distance': '6', 'enable-rcon': 'false'}
    p = os.path.join(root, 'server.properties')
    lines = open(p).read().splitlines() if os.path.exists(p) else []
    seen = set()
    for i, line in enumerate(lines):
        k = line.split('=', 1)[0]
        if k in props:
            lines[i] = f'{k}={props[k]}'
            seen.add(k)
    lines += [f'{k}={v}' for k, v in props.items() if k not in seen]
    open(p, 'w').write('\n'.join(lines) + '\n')
    json.dump([{'uuid': USER_UUID, 'name': USER, 'level': 4, 'bypassesPlayerLimit': False}],
              open(os.path.join(root, 'ops.json'), 'w'))
    log(f'server: unpacked to {root}')
    return root


class Server:
    def __init__(self, root):
        self.root, self.proc, self.out = root, None, os.path.join(root, 'release_check_server.log')

    def start(self, xmx='5G'):
        launcher = 'fabric-server-launch.jar' if os.path.exists(os.path.join(self.root, 'fabric-server-launch.jar')) \
            else next(f for f in os.listdir(self.root) if f.endswith('.jar'))
        self.proc = subprocess.Popen([java(), f'-Xmx{xmx}', '-jar', launcher, 'nogui'], cwd=self.root,
                                     stdin=subprocess.PIPE, stdout=open(self.out, 'w'), stderr=subprocess.STDOUT,
                                     start_new_session=True)

    def text(self):
        return open(self.out, encoding='utf-8', errors='replace').read() if os.path.exists(self.out) else ''

    def wait(self, pattern, timeout=900):
        t0 = time.time()
        while time.time() - t0 < timeout:
            if pattern in self.text():
                return True
            if self.proc.poll() is not None:
                return False
            time.sleep(2)
        return False

    def command(self, line):
        self.proc.stdin.write(line.encode() + b'\n')
        self.proc.stdin.flush()

    def stop(self):
        if not self.proc or self.proc.poll() is not None:
            return
        try:
            self.command('stop')
            self.proc.wait(180)
        except Exception:
            os.killpg(self.proc.pid, signal.SIGTERM)


def scene(name, out, args, log):
    """One test game; returns its log text."""
    env = dict(os.environ, DC_OUT=out)
    t0 = time.time()
    subprocess.run(['sh', os.path.join(HERE, 'dcrun.sh'), name] + args, cwd=HERE, env=env)
    # The game log; the gradle output (NAME.log) repeats it and is only read when the game wrote no log at all.
    text = ''
    for f in (f'{name}.latest.log', f'{name}.log'):
        p = os.path.join(out, f)
        if os.path.exists(p):
            text = open(p, encoding='utf-8', errors='replace').read()
            break
    log(f'{name}: {int(time.time() - t0)} s')
    return text


def parse(tag, text):
    """[tag] CHECK name PASS|FAIL: details  and  [tag] RESULT ..."""
    checks = []
    for m in re.finditer(r'\[' + tag + r'\] CHECK (.+?) (PASS|FAIL): ?(.*)', text):
        checks.append({'check': m.group(1), 'ok': m.group(2) == 'PASS', 'details': m.group(3)[:400]})
    return checks


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--client-zip', required=True)
    ap.add_argument('--server-zip', required=True)
    ap.add_argument('--jars', required=True, help='folder with the client jars of the pack (not the run dir)')
    ap.add_argument('--out', default=os.path.join(os.environ.get('SP', '/tmp'), 'release_check'))
    ap.add_argument('--only', default='crafting,cooking,crates,server')
    ap.add_argument('--lock', default=os.path.join(os.environ.get('SP', '/tmp'), 'ref', 'build.lock'))
    a = ap.parse_args()
    if os.path.abspath(a.jars) == os.path.abspath(os.path.join(RUN, 'mods')):
        sys.exit('--jars must not be the run dir: it is emptied first')
    only = set(a.only.split(','))
    os.makedirs(a.out, exist_ok=True)
    lines = []

    def log(s):
        s = time.strftime('%H:%M:%S ') + s
        print(s, flush=True)
        lines.append(s)

    os.makedirs(os.path.dirname(a.lock), exist_ok=True)
    lock = open(a.lock, 'w')
    log(f'waiting for the lock {a.lock}')
    fcntl.flock(lock, fcntl.LOCK_EX)
    log('lock taken')
    results = []

    def add(group, checks, missing_ok=False):
        if not checks and not missing_ok:
            checks = [{'check': 'scene ran and reported', 'ok': False, 'details': 'no CHECK lines in the log'}]
        for c in checks:
            c['group'] = group
            results.append(c)
            log(f"{group}: {'PASS' if c['ok'] else 'FAIL'} {c['check']} - {c['details'][:160]}")

    missing = prepare_client(a.jars, a.client_zip, log)
    if missing:
        add('setup', [{'check': 'all pack jars present', 'ok': False, 'details': str(missing)}])
    user = ['-Puser=' + USER]
    if 'crafting' in only:
        add('singleplayer crafting', parse('craft', scene('rc_crafting', a.out, ['-Pscene=crafting'] + user, log)))
    if 'cooking' in only:
        text = scene('rc_cooking', a.out, ['-Pscene=cooking'] + user, log)
        m = re.search(r'\[cooking\] RESULT (PASS|FAIL):? ?(.*)', text)
        add('cooking table', [{'check': 'Cooking for Blockheads cooking table', 'ok': bool(m and m.group(1) == 'PASS'),
                               'details': m.group(2) if m else 'no RESULT line'}])
    if 'crates' in only:
        text = scene('rc_crates', a.out, ['-Pscene=crates'] + user, log)
        found = re.findall(r'\[crates\] RESULT (.*?): (\d+) of (\d+) openings gave nothing', text)
        add('loot crates', [{'check': f'crates: {what}', 'ok': lost == '0' and total != '0',
                             'details': f'{lost} of {total} openings gave nothing'} for what, lost, total in found])
    if 'server' in only:
        root = prepare_server(a.server_zip, os.path.join(a.out, 'server'), log)
        srv = Server(root)

        def boot(check):
            srv.start()
            up = srv.wait('Done (', 900)
            errors = [l for l in srv.text().splitlines() if '/ERROR]' in l]
            add('server', [{'check': check, 'ok': up, 'details': f'{len(errors)} ERROR lines in the boot log'
                            + (': ' + ' | '.join(e[:120] for e in errors[:3]) if errors else '')}])
            return up

        up = boot('server pack starts and creates its world')
        if up:
            # A real server runs on a world loaded from disk, and only then is the pack's own data pack
            # (wover-packs/dreamcraft-fixes) active. So stop, start again and check that it is.
            srv.stop()
            shutil.copy(srv.out, os.path.join(a.out, 'server_first_boot.log'))
            up = boot('server starts again on its world')
        if up:
            srv.command('datapack list enabled')
            time.sleep(5)
            m = re.search(r'enabled: (.*)', srv.text())
            add('server', [{'check': "the pack's data pack is active", 'ok': bool(m and 'dreamcraft' in m.group(1).lower()),
                            'details': m.group(1)[:300] if m else 'no answer to /datapack list enabled'}])
            add('server crafting', parse('craft', scene('rc_crafting_server', a.out,
                                                         ['-Pscene=crafting', f'-Pserver=127.0.0.1:{PORT}'] + user, log)))
        srv.stop()
        shutil.copy(srv.out, os.path.join(a.out, 'server_boot.log'))
    failed = [r for r in results if not r['ok']]
    json.dump({'client_zip': a.client_zip, 'server_zip': a.server_zip, 'checks': results,
               'failed': len(failed)}, open(os.path.join(a.out, 'report.json'), 'w'), indent=1)
    with open(os.path.join(a.out, 'report.md'), 'w') as f:
        f.write(f'# Release check\n\n- Client: `{os.path.basename(a.client_zip)}`\n- Server: `{os.path.basename(a.server_zip)}`\n'
                f'- Result: **{"PASS" if not failed else f"FAIL ({len(failed)} of {len(results)})"}**\n\n'
                '| Group | Check | Result | Details |\n| --- | --- | --- | --- |\n')
        for r in results:
            f.write(f"| {r['group']} | {r['check']} | {'PASS' if r['ok'] else '**FAIL**'} | "
                    f"{r['details'].replace('|', '/')[:200]} |\n")
        f.write('\n## Log\n\n```\n' + '\n'.join(lines) + '\n```\n')
    log(f'report: {os.path.join(a.out, "report.md")} - {len(results) - len(failed)}/{len(results)} PASS')
    return 1 if failed else 0


if __name__ == '__main__':
    sys.exit(main())
