#!/usr/bin/env python3
"""ledger_check.py SERVER-PACK.zip QUESTICONS.jar DCTEST-SERVER.jar OUT [on|off ...]

Checks Quest Icons' pack fix ledger_fake_players on the server pack (20.12.2026). Ledger 1.3.25 writes a player into its
players table, with the name, when the player joins; when it saves an action of a player it does not know, it adds the
row without a name, the database refuses it (NOT NULL constraint failed: players.player_name), and Ledger retries the
same batch for good: nothing is saved any more (community server 19.12.2026: 185,000 actions stuck after 11 hours).
The fake players that machines use to break or place blocks never join.

Each run unpacks nothing twice: OUT/base is the unpacked server pack, OUT/<switch> a hard-linked copy with the Quest Icons
jar under test, the test-only mod tools/dctest-server (/dctestfake break <pos> <uuid> <name>), the switch in
config/questsicons/pack_options.json and Ledger's queueTimeoutMin at 1 (files that change are replaced, never written
through the hard link). Four blocks at y 100, z 1000 are broken by fake players:
  x 1000  the default Fabric fake player [Minecraft] 41c82c87-7afb-4024-ba57-13d2c99cae77
  x 1001  a fake player with a long name, [QI Test Machine Long] (the column takes 16 characters)
  x 1002  the profile (3f0b9c4e-..., RealPlayer)
  x 1003  the same UUID with another name, [Owner Machine]: Ledger knows the UUID by then, so it stays RealPlayer
Then `ledger status`, stop, and OUT/<switch>/.../releasecheck/ledger.sqlite is read.
  on:  all four actions saved under [Minecraft], [QI Test Machine, RealPlayer, RealPlayer; one row per UUID; queue 0;
       no NOT NULL line; the fix is active and added exactly three players
  off: the NOT NULL line, none of the four saved (the bug, so the test shows the fix is what helps)
Report: OUT/ledger_report.json. Exit 1 when a check fails.
"""
import json, os, re, shutil, sqlite3, subprocess, sys, time, uuid

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import release_check as rc  # noqa: E402

DEFAULT = ('41c82c87-7afb-4024-ba57-13d2c99cae77', '[Minecraft]')
LONG = ('7e1d6a2c-0b1a-4c3e-9d55-2f6b8a9c0d11', '[QI Test Machine Long]')
REAL = ('3f0b9c4e-5d6a-4b7c-8e9f-a0b1c2d3e4f5', 'RealPlayer')
OWNER = (REAL[0], '[Owner Machine]')
BREAKS = [(1000, DEFAULT), (1001, LONG), (1002, REAL), (1003, OWNER)]
EXPECT_ON = {1000: '[Minecraft]', 1001: '[QI Test Machine', 1002: 'RealPlayer', 1003: 'RealPlayer'}


def log(*a):
    print(time.strftime('%H:%M:%S'), *a, flush=True)


def replace(path, text):
    """Writes a file of a hard-linked copy without touching the original: new file, then rename over the link."""
    tmp = path + '.tmp'
    with open(tmp, 'w', encoding='utf-8') as f:
        f.write(text)
    os.replace(tmp, path)


def prepare(base_root, out, switch, qi_jar, fake_jar):
    dest = os.path.join(out, switch)
    if os.path.isdir(dest):
        shutil.rmtree(dest)
    subprocess.run(['cp', '-al', base_root, dest], check=True)
    mods = os.path.join(dest, 'mods')
    old = [f for f in os.listdir(mods) if f.startswith('QuestIcons-') and f.endswith('.jar')]
    for f in old:
        os.remove(os.path.join(mods, f))
    shutil.copy(qi_jar, mods)
    shutil.copy(fake_jar, mods)
    opts_path = os.path.join(dest, 'config', 'questsicons', 'pack_options.json')
    opts = json.load(open(opts_path, encoding='utf-8'))
    opts.setdefault('pack_fixes', {})['ledger_fake_players'] = switch == 'on'
    replace(opts_path, json.dumps(opts, indent=2) + '\n')
    toml = os.path.join(dest, 'config', 'ledger.toml')
    text = open(toml, encoding='utf-8').read() if os.path.exists(toml) else '[database]\n'
    text = re.sub(r'queueTimeoutMin = \d+', 'queueTimeoutMin = 1', text) if 'queueTimeoutMin' in text \
        else text.replace('[database]\n', '[database]\nqueueTimeoutMin = 1\n', 1)
    replace(toml, text)
    for world in ('releasecheck', 'world'):
        if os.path.exists(os.path.join(dest, world)):
            shutil.rmtree(os.path.join(dest, world))
    if os.path.exists(os.path.join(dest, 'release_check_server.log')):
        os.remove(os.path.join(dest, 'release_check_server.log'))
    log(f'{switch}: {dest} (Quest Icons {os.path.basename(qi_jar)} instead of {old}, switch {switch})')
    return dest


def queue_size(srv):
    m = srv.ask('ledger status', re.compile(r'Database Queue: (\d+)'), 30)
    return int(m.group(1)) if m else None


def read_db(root):
    path = os.path.join(root, 'releasecheck', 'ledger.sqlite')
    if not os.path.exists(path):
        return None, None
    con = sqlite3.connect(f'file:{path}?mode=ro', uri=True)
    actions = con.execute('SELECT a.x, s.name, p.player_name, p.player_id FROM actions a '
                          'LEFT JOIN players p ON a.player_id = p.id LEFT JOIN sources s ON a.source = s.id '
                          'WHERE a.y = 100 AND a.z = 1000 AND a.x BETWEEN 1000 AND 1003 ORDER BY a.x').fetchall()
    players = con.execute('SELECT player_id, player_name FROM players').fetchall()
    con.close()

    def as_uuid(v):
        if isinstance(v, bytes) and len(v) == 16:
            return str(uuid.UUID(bytes=v))
        return str(v).lower()
    return ([(x, src, name, as_uuid(pid) if pid is not None else None) for x, src, name, pid in actions],
            [(as_uuid(pid), name) for pid, name in players])


def run(root, switch):
    srv = rc.Server(root)
    srv.start(xmx='5G')
    done = srv.wait(re.compile(r'\]: Done \(([\d.]+)s\)'), 900)
    log(f'{switch}: server', f'Done in {done.group(1)} s' if done else 'did not start')
    facts = {'started': bool(done)}
    if not done:
        srv.stop()
        return facts, srv.text()
    srv.ask('forceload add 1000 1000 1003 1000', re.compile(r'(?i)marked|chunk'), 60)
    for x, _ in BREAKS:
        srv.ask(f'setblock {x} 100 1000 minecraft:stone', re.compile(r'(?i)changed the block|could not set'), 30)
    facts['broken'] = []
    for x, (uid, name) in BREAKS:
        m = srv.ask(f'dctestfake break {x} 100 1000 {uid} {name}', re.compile(r'\[dctestfake\] .*: (true|false)'), 30)
        facts['broken'].append(bool(m and m.group(1) == 'true'))
    log(f'{switch}: fake players broke the blocks:', facts['broken'])
    time.sleep(8)  # Ledger saves every 10 ticks
    facts['queue'] = queue_size(srv)
    time.sleep(5)
    facts['queue_later'] = queue_size(srv)
    log(f'{switch}: Ledger queue', facts['queue'], '->', facts['queue_later'])
    t0 = time.time()
    srv.stop()
    facts['stop_seconds'] = round(time.time() - t0)
    return facts, srv.text()


def check(switch, facts, text, actions, players):
    checks = []

    def add(name, ok, detail=''):
        checks.append({'check': name, 'ok': bool(ok), 'detail': detail})
        log(f'  [{switch}] {"PASS" if ok else "FAIL"} {name}', detail)
    notnull = [l for l in text.splitlines() if 'NOT NULL constraint failed' in l]
    added = re.findall(r'Pack fix ledger_fake_players: Ledger did not know the player (.+?) \(([0-9a-f-]+)\)', text)
    add('server started', facts.get('started'))
    add('the fake players broke all four blocks', facts.get('broken') == [True] * 4, str(facts.get('broken')))
    if switch == 'on':
        add('the fix is active (log line)', 'Pack fix ledger_fake_players is active' in text)
        add('no NOT NULL constraint failure', not notnull, notnull[0][:200] if notnull else '')
        got = {x: name for x, src, name, _ in actions or [] if src == 'player'}  # setblock rows come from 'command'
        add('all four actions saved under the expected names', got == EXPECT_ON, str(got))
        ids = [pid for pid, _ in players or []]
        add('one players row per UUID', len(ids) == len(set(ids)), str(players))
        add('the known UUID kept its name (RealPlayer, not [Owner Machine])',
            [n for pid, n in players or [] if pid == REAL[0]] == ['RealPlayer'], str(players))
        add('three players added by the fix, each once', sorted(n for n, _ in added) ==
            sorted(['[Minecraft]', '[QI Test Machine', 'RealPlayer']), str(added))
        add('Ledger queue empty', facts.get('queue_later') == 0, str(facts.get('queue_later')))
    else:
        add('the fix is not active', 'Pack fix ledger_fake_players is active' not in text)
        add('bug reproduced: NOT NULL constraint failed: players.player_name', notnull,
            notnull[0][:200] if notnull else 'no such line')
        by_players = [r for r in actions or [] if r[1] == 'player']
        add('bug reproduced: none of the four actions saved', actions is not None and not by_players, str(by_players))
    return checks


def main(argv):
    if len(argv) < 5:
        sys.exit(__doc__)
    server_zip, qi_jar, fake_jar, out = argv[1:5]
    switches = argv[5:] or ['on', 'off']
    os.makedirs(out, exist_ok=True)
    base = os.path.join(out, 'base')
    if not os.path.isdir(base):
        rc.prepare_server(server_zip, base, log)
    roots = [d for d in os.listdir(base) if os.path.isdir(os.path.join(base, d))]
    base_root = os.path.join(base, roots[0]) if len(roots) == 1 else base
    report = {'qi_jar': os.path.basename(qi_jar), 'runs': {}}
    ok = True
    for switch in switches:
        root = prepare(base_root, out, switch, qi_jar, fake_jar)
        facts, text = run(root, switch)
        actions, players = read_db(root)
        log(f'{switch}: saved actions', actions, '| players', players)
        checks = check(switch, facts, text, actions, players)
        ok &= all(c['ok'] for c in checks)
        report['runs'][switch] = {'facts': facts, 'actions': actions, 'players': players, 'checks': checks}
    report['ok'] = ok
    json.dump(report, open(os.path.join(out, 'ledger_report.json'), 'w'), indent=2)
    passed = sum(c['ok'] for r in report['runs'].values() for c in r['checks'])
    total = sum(len(r['checks']) for r in report['runs'].values())
    log(f'RESULT {passed}/{total}', 'PASS' if ok else 'FAIL')
    sys.exit(0 if ok else 1)


if __name__ == '__main__':
    main(sys.argv)
