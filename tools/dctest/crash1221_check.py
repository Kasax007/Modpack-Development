#!/usr/bin/env python3
"""crash1221_check.py BASE_ROOT QUESTICONS.jar DCTEST-SERVER.jar OUT [on|off ...]

Checks Quest Icons 1.3.13 on the unpacked server pack BASE_ROOT (21.12.2026), with the pack's current quests and
pack_options.json from pack/overrides, the Quest Icons jar under test and the test-only mod tools/dctest-server:

1. Pack fix ledger_container_close. The community server crashed on 20.12. and 21.12.2026 when a player left with a
   container open: Ledger reads its note of the container when the screen closes, its own lookup gave null
   (NullPointerException in AbstractContainerMenuMixin.ledgerCloseScreenLogChanges) and the exception ended the server
   tick. /dctestfake ledgerclose puts 3 paper into a chest the way Ledger sees a player do it and closes the menu:
     plain    nothing else                             on and off: closes, Ledger logs the insert
     mutate   the paper's data changes in place         on: closes, chest closed, insert logged; off: NullPointerException
     foreign  Ledger's note holds an entry it cannot read  on: closes, chest closed; off: ClassCastException
2. Pack fix worldgen_read_warnings. The Graveyard's overrun villages log "Detected unsafe terrain read during worldgen"
   for every block they check (1.47 million lines, 447 MB in 13 hours on the community server). An overrun village is
   located and the chunks around it are generated: on: at most 3 such lines per kind and a "counted" line; off: more.
3. (run "teams", on a server with only Fabric API, Quest Icons and the test mod: test players that never joined are not
   welcome to other mods, Open Parties and Claims crashed the full pack on them) Choosing how to join a quest team:
   test players (/dctestteam) with different progress join a team with each choice; the owner declines and accepts the
   choices that replace the team's progress.
Report: OUT/crash1221_report.json. Exit 1 when a check fails.
"""
import json, os, re, shutil, sqlite3, subprocess, sys, time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import release_check as rc  # noqa: E402
from ledger_check import replace, log  # noqa: E402

PACK = os.path.normpath(os.path.join(HERE, '..', '..', 'pack', 'overrides'))
FIXES = ('ledger_container_close', 'worldgen_read_warnings')
CHESTS = [(2000, 'plain'), (2002, 'mutate'), (2004, 'foreign')]
VILLAGES = ['graveyard:overrun_plains_village', 'graveyard:overrun_snowy_village', 'graveyard:overrun_savanna_village',
            'graveyard:overrun_taiga_village']
Q = ['888E3C1881693962', 'FE72233EC340B363', '216048F2731E7BAA', 'EC2BFEBFEEC4C132', 'B72E65180A66810D',
     '92ED4CD3E7475471', 'E39B04A8BAC71EE9']
UNSAFE = 'Detected unsafe terrain read during worldgen'


def prepare(base_root, out, switch, qi_jar, fake_jar):
    dest = os.path.join(out, switch)
    if os.path.isdir(dest):
        shutil.rmtree(dest)
    subprocess.run(['cp', '-al', base_root, dest], check=True)
    mods = os.path.join(dest, 'mods')
    for f in os.listdir(mods):
        if f.startswith('QuestIcons-') and f.endswith('.jar'):
            os.remove(os.path.join(mods, f))
    if switch == 'teams':  # only Fabric API, Quest Icons and the test mod
        api = [f for f in os.listdir(mods) if f.startswith('fabric-api-') and f.endswith('.jar')]
        shutil.rmtree(mods)  # only unlinks: the base keeps its files
        os.makedirs(mods)
        for f in api:
            shutil.copy(os.path.join(base_root, 'mods', f), mods)
    shutil.copy(qi_jar, mods)
    shutil.copy(fake_jar, mods)
    quests = os.path.join(dest, 'config', 'questsicons', 'quests')
    if os.path.isdir(quests):
        shutil.rmtree(quests)  # only unlinks: the base keeps its files
    shutil.copytree(os.path.join(PACK, 'config', 'questsicons', 'quests'), quests)
    opts = json.load(open(os.path.join(PACK, 'config', 'questsicons', 'pack_options.json'), encoding='utf-8'))
    fixes = opts.setdefault('pack_fixes', {})
    fixes['ledger_fake_players'] = True  # so Ledger can save what the test's fake player does
    for fix in FIXES:
        fixes[fix] = switch == 'on'
    replace(os.path.join(dest, 'config', 'questsicons', 'pack_options.json'), json.dumps(opts, indent=2) + '\n')
    for world in ('releasecheck', 'world'):
        if os.path.exists(os.path.join(dest, world)):
            shutil.rmtree(os.path.join(dest, world))
    if os.path.exists(os.path.join(dest, 'release_check_server.log')):
        os.remove(os.path.join(dest, 'release_check_server.log'))
    log(f'{switch}: {dest} ({os.path.basename(qi_jar)}, {", ".join(FIXES)} {switch})')
    return dest


def worldgen(srv, facts):
    for s in VILLAGES:
        m = srv.ask(f'locate structure {s}', re.compile(r'(?:is at \[(-?\d+), [^,\]]+, (-?\d+)\]|Could not find|no structure)'), 240)
        if m and m.group(1):
            facts['village'] = [s, int(m.group(1)), int(m.group(2))]
            break
    if 'village' not in facts:
        return
    _, x, z = facts['village']
    mark = len(srv.text())
    srv.ask(f'forceload add {x - 48} {z - 48} {x + 48} {z + 48}', re.compile(r'(?i)marked|chunk'), 60)
    t0, last, still = time.time(), -1, 0
    while time.time() - t0 < 240:  # until the lines stop growing (chunks generated)
        time.sleep(5)
        text = srv.text()[mark:]
        n = text.count(UNSAFE) + text.count('Pack fix worldgen_read_warnings')
        still = still + 5 if n == last else 0
        last = n
        if time.time() - t0 > 40 and still >= 25:
            break
    srv.ask('forceload remove all', re.compile(r'(?i)unmarked|chunk'), 60)
    text = srv.text()[mark:]
    lines = [l for l in text.splitlines() if UNSAFE in l]
    kinds = {}
    for l in lines:
        k = l.split('), step: ', 1)[-1]
        kinds[k] = kinds.get(k, 0) + 1
    facts['unsafe_lines'] = len(lines)
    facts['unsafe_kinds'] = kinds
    facts['counted_lines'] = [l.split(']: ', 1)[-1][:220] for l in text.splitlines() if 'Pack fix worldgen_read_warnings:' in l]
    facts['worldgen_seconds'] = round(time.time() - t0)


TEAM = [  # (who, command); who None = console
    (None, 'dctestteam spawn Alpha'), (None, 'dctestteam spawn Beta'), (None, 'dctestteam spawn Delta'),
    (None, 'dctestteam spawn Epsilon'), (None, 'dctestteam spawn Zeta'), (None, 'dctestteam spawn Eta'),
    (None, 'dctestteam spawn Theta'),
    (None, f'quests complete {Q[0]} Alpha'), (None, f'quests complete {Q[1]} Alpha'),
    (None, f'quests complete {Q[2]} Beta'), (None, f'quests complete {Q[3]} Delta'), (None, f'quests complete {Q[4]} Epsilon'),
    (None, f'quests complete {Q[5]} Eta'), (None, f'quests complete {Q[6]} Eta'),
    ('Alpha', 'quests team create Alphas'), ('Alpha', 'quests team info'),
    ('Beta', 'quests team info'), ('Eta', 'quests team info'), ('Zeta', 'quests team info'),
    ('Alpha', 'quests team invite Beta'),
    ('Beta', 'quests team join Alpha'),                 # 1 choices
    ('Beta', 'quests team join Alpha mine'),            # 2 the owner is asked ...
    ('Alpha', 'quests team decline Beta'),              # ... and declines
    ('Beta', 'quests team info'),
    ('Beta', 'quests team join Alpha fresh'),           # 3 asked again ...
    ('Alpha', 'quests team accept Beta'),               # ... and agrees
    ('Alpha', 'quests team info'),
    ('Alpha', 'quests team invite Delta'), ('Delta', 'quests team join Alpha combine'), ('Alpha', 'quests team info'),
    ('Alpha', 'quests team invite Epsilon'), ('Epsilon', 'quests team join Alpha team'), ('Alpha', 'quests team info'),
    ('Alpha', 'quests team invite Zeta'), ('Zeta', 'quests team join Alpha'), ('Alpha', 'quests team info'),
    ('Alpha', 'quests team invite Eta'), ('Eta', 'quests team join Alpha mine'), ('Alpha', 'quests team accept Eta'),
    ('Alpha', 'quests team info'),
    ('Theta', 'quests team join Alpha combine'),        # not invited
    ('Alpha', 'quests team invite Theta'), ('Theta', 'quests team join Alpha merge'),  # unknown choice
    ('Alpha', 'quests team accept Theta'),              # no request
    ('Beta', 'quests team leave'), ('Beta', 'quests team info'),
]


def teams(srv, facts):
    mark = len(srv.text())
    for who, cmd in TEAM:
        line = cmd if who is None else f'dctestteam as {who} {cmd}'
        srv.command(line)
        time.sleep(0.6)
    time.sleep(3)
    out = [l.split('[dctestteam] ', 1)[1] for l in srv.text()[mark:].splitlines() if '[dctestteam] ' in l]
    facts['team_log'] = out


def run(root, switch):
    srv = rc.Server(root)
    srv.start(xmx='6G')
    done = srv.wait(re.compile(r'\]: Done \(([\d.]+)s\)'), 900)
    log(f'{switch}: server', f'Done in {done.group(1)} s' if done else 'did not start')
    facts = {'started': bool(done)}
    if not done:
        srv.stop()
        return facts, srv.text()
    if switch == 'teams':
        teams(srv, facts)
        srv.command('dctestteam removeall')
        log(f'{switch}: team steps logged', len(facts['team_log']))
        time.sleep(3)
        srv.stop()
        return facts, srv.text()
    srv.ask('forceload add 2000 2000 2004 2000', re.compile(r'(?i)marked|chunk'), 60)
    facts['close'] = {}
    for x, mode in CHESTS:
        m = srv.ask(f'dctestfake ledgerclose {x} 100 2000 {mode}', re.compile(r'\[dctestfake\] ledgerclose ' + mode + r': (.*)'), 60)
        facts['close'][mode] = m.group(1).strip() if m else None
        log(f'{switch}: ledgerclose {mode}:', facts['close'][mode])
    worldgen(srv, facts)
    log(f'{switch}: worldgen', facts.get('village'), 'unsafe lines', facts.get('unsafe_lines'), 'counted', len(facts.get('counted_lines') or []))
    time.sleep(8)
    srv.stop()
    return facts, srv.text()


def read_db(root):
    path = os.path.join(root, 'releasecheck', 'ledger.sqlite')
    if not os.path.exists(path):
        return None
    con = sqlite3.connect(f'file:{path}?mode=ro', uri=True)
    names = {n.lower(): n for (n,) in con.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    ai, oi = names.get('actionidentifiers'), names.get('objectidentifiers')
    try:
        rows = con.execute(f'SELECT a.x, ai.action_identifier, o.identifier FROM {names.get("actions", "actions")} a '
                           f'JOIN {ai} ai ON a.action_id = ai.id LEFT JOIN {oi} o ON a.object_id = o.id '
                           'WHERE a.y = 100 AND a.z = 2000 AND a.x BETWEEN 2000 AND 2004 ORDER BY a.x').fetchall()
    except sqlite3.Error as e:
        log('Ledger database not readable as expected:', e, sorted(names))
        rows = None
    con.close()
    return rows


def check(switch, facts, text, rows):
    checks = []

    def add(name, ok, detail=''):
        checks.append({'check': name, 'ok': bool(ok), 'detail': str(detail)[:300]})
        log(f'  [{switch}] {"PASS" if ok else "FAIL"} {name}', str(detail)[:200])
    if switch == 'teams':
        add('server started', facts.get('started'))
        team_checks(facts.get('team_log') or [], add)
        return checks
    close = facts.get('close') or {}
    inserts = {x for x, act, obj in rows or [] if act == 'item-insert' and obj == 'minecraft:paper'}
    add('server started', facts.get('started'))
    for fix in FIXES:
        active = f'Pack fix {fix} is active' in text
        add(f'{fix} {"active" if switch == "on" else "not active"}', active == (switch == 'on'))
    add('plain: the chest closes, nothing thrown, chest not left open', (close.get('plain') or '').startswith('closed') and 'after 0' in close['plain'], close.get('plain'))
    add('plain: Ledger logged the 3 paper put in', 2000 in inserts, rows)
    if switch == 'on':
        add('mutate: closes without an exception (was the crash)', (close.get('mutate') or '').startswith('closed'), close.get('mutate'))
        add('mutate: the chest is closed again (open count 0)', 'after 0' in (close.get('mutate') or ''), close.get('mutate'))
        add('mutate: Ledger still logged the insert (its note was rebuilt)', 2002 in inserts, rows)
        add('mutate: log line of the rebuild', 'Pack fix ledger_container_close: an item in a closed container had changed' in text)
        add('foreign: closes without an exception', (close.get('foreign') or '').startswith('closed'), close.get('foreign'))
        add('foreign: the chest is closed again (open count 0)', 'after 0' in (close.get('foreign') or ''), close.get('foreign'))
        add('foreign: log line that Ledger could not log it', 'Pack fix ledger_container_close: Ledger could not log a closed container' in text)
    else:
        add('bug reproduced: mutate throws the NullPointerException of the crash', 'NullPointerException' in (close.get('mutate') or ''), close.get('mutate'))
        add('bug reproduced: the chest stays open (stopOpen skipped)', 'after 1' in (close.get('mutate') or ''), close.get('mutate'))
        add('foreign throws a ClassCastException', 'ClassCastException' in (close.get('foreign') or ''), close.get('foreign'))
    for mode in ('plain', 'mutate', 'foreign'):
        add(f'{mode}: the paper is still in the chest', (close.get(mode) or '').endswith('3 minecraft:paper'), close.get(mode))
    kinds = facts.get('unsafe_kinds') or {}
    if facts.get('village'):
        if switch == 'on':
            add('worldgen: at most 3 full lines per kind', kinds and max(kinds.values()) <= 3, kinds)
            add('worldgen: further reads counted (log line)', facts.get('counted_lines'), facts.get('counted_lines'))
        else:
            add('worldgen: without the fix more than 3 lines for a kind', kinds and max(kinds.values()) > 3, kinds)
    else:
        add('worldgen: an overrun village was found', False, 'no village')
    return checks


def team_checks(log_lines, add):
    def got(who, *parts):
        return [l for l in log_lines if l.startswith(f'{who} got:') or l.startswith(f'{who} result:')
                if all(p in l for p in parts)]

    def counts(who):
        return [int(m.group(1)) for l in log_lines if l.startswith(f'{who} result: Team')
                for m in [re.search(r'\((\d+) quests done\)', l)] if m]
    alpha = counts('Alpha')
    add('team: Alpha has a team with 2+ quests at the start', alpha and alpha[0] >= 2, alpha)
    choices = got('Beta', 'Choose how to join')
    add('team: Beta, with other progress, gets the choices (4 clickable)', choices and all(
        f'/quests team join Alpha {c}' in choices[0] for c in ('combine', 'team', 'mine', 'fresh')), choices[:1])
    add('team: "mine" asks the owner (Accept/Decline clickable)', got('Alpha', 'wants to join your team', '/quests team accept Beta', '/quests team decline Beta'),
        got('Alpha', 'wants to join'))
    add('team: Beta is told the owner must agree', got('Beta', 'has to agree first'))
    beta_info = [l for l in log_lines if l.startswith('Beta result: Team')]
    add('team: declined: Beta is told and stays in an own team', got('Beta', 'did not agree') and len(beta_info) >= 2
        and ': Beta (' in beta_info[1], beta_info[:2])
    add('team: "fresh" accepted: Beta joined and the team starts over', got('Beta', 'The team starts the quests over'), got('Beta', 'joined'))
    add('team: the owner is told the team starts over', got('Alpha', 'the team starts the quests over'))
    add('team: after "fresh" the team has fewer quests done than before', len(alpha) >= 2 and alpha[1] < alpha[0], alpha)
    add('team: "combine": Delta joined and the team gained Delta\'s quest', got('Delta', 'was added to the team') and len(alpha) >= 3 and alpha[2] == alpha[1] + 1, alpha)
    add('team: "team": Epsilon took the team\'s progress, the team count unchanged', got('Epsilon', "took over the team's quest progress") and len(alpha) >= 4 and alpha[3] == alpha[2], alpha)
    add('team: Zeta without own progress joins directly (no choices)', got('Zeta', 'now share its quest progress') and not got('Zeta', 'Choose how to join'))
    eta = counts('Eta')
    # after "fresh" the team has only the quests without tasks (alpha[1]); Eta brings two quests
    add('team: "mine" accepted: the team now has Eta\'s progress (Delta\'s quest gone)', got('Eta', 'The team now has your quest progress')
        and len(alpha) >= 6 and alpha[5] == alpha[1] + 2, (alpha, eta))
    add('team: not invited is refused', got('Theta', 'no invitation'))
    add('team: an unknown choice is refused', got('Theta', 'Unknown choice merge'))
    add('team: accept without a request is refused', got('Alpha', 'no open request'))
    beta = counts('Beta')
    add('team: Beta leaves and keeps a copy of the progress made together', got('Beta', 'You left the team') and beta and beta[-1] == alpha[-1], (beta, alpha))
    add('team: no command error', not [l for l in log_lines if 'unexpected error' in l.lower() or 'exception' in l.lower()],
        [l for l in log_lines if 'error' in l.lower()][:3])


def main(argv):
    if len(argv) < 5:
        sys.exit(__doc__)
    base_root, qi_jar, fake_jar, out = argv[1:5]
    switches = argv[5:] or ['on', 'off']
    os.makedirs(out, exist_ok=True)
    report = {'qi_jar': os.path.basename(qi_jar), 'runs': {}}
    ok = True
    for switch in switches:
        root = prepare(base_root, out, switch, qi_jar, fake_jar)
        facts, text = run(root, switch)
        rows = read_db(root) if switch != 'teams' else None
        log(f'{switch}: Ledger rows', rows)
        checks = check(switch, facts, text, rows)
        ok &= all(c['ok'] for c in checks)
        report['runs'][switch] = {'facts': facts, 'rows': rows, 'checks': checks}
        json.dump(report, open(os.path.join(out, 'crash1221_report.json'), 'w'), indent=2)
    report['ok'] = ok
    json.dump(report, open(os.path.join(out, 'crash1221_report.json'), 'w'), indent=2)
    passed = sum(c['ok'] for r in report['runs'].values() for c in r['checks'])
    total = sum(len(r['checks']) for r in report['runs'].values())
    log(f'RESULT {passed}/{total}', 'PASS' if ok else 'FAIL')
    sys.exit(0 if ok else 1)


if __name__ == '__main__':
    main(sys.argv)
