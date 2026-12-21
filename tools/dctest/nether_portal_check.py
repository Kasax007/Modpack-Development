#!/usr/bin/env python3
"""nether_portal_check.py SERVER-PACK.zip OUT [default|fix ...]

Checks why a new Nether portal can lead onto the Nether roof (community server, 20.12.2026) and the fix.
Incendium (in Dreamcraft since V1.7.0) makes the Nether 192 blocks high: its roof is at y 186-191, and its dimension
type sets logical_height 192, so a new portal may be placed up to y 187. Worlds started before V1.7.0 still have the
vanilla Nether in the chunks explored then, with the roof at y 123-127: there the free space on top of the old roof
(y 128 and up) is a valid place for a new portal.

The test builds such an old roof in the Nether around 0/0 (netherrack up to y 122, bedrock 123-127, air 128-191),
an Overworld portal at 0..3/100..104/0, and lets a pig walk through it; then `locate poi minecraft:nether_portal`
says where the game built the Nether side.
  default  the pack as it is: the portal stands on the old roof (y 128 or more)
  fix      wover-packs/dreamcraft-fixes with data/minecraft/dimension_type/the_nether.json = Incendium's with
           logical_height 128: the portal is built below the roof
Both runs also check two admin items of 20.12.2026: Essential Commands' /repair (registered only with
enable_repair=true, set in the fix run) and the vanilla way to repair an item without a mod (`item modify` with an
inline set_damage modifier, on a chest slot; 26.3 names the modifier by "type", no longer "function"). Report OUT/nether_report.json.
"""
import json, os, re, shutil, subprocess, sys, time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import release_check as rc  # noqa: E402

FIX_PACK_FILE = 'wover-packs/dreamcraft-fixes/data/minecraft/dimension_type/the_nether.json'


def log(*a):
    print(time.strftime('%H:%M:%S'), *a, flush=True)


def replace(path, text):
    tmp = path + '.tmp'
    with open(tmp, 'w', encoding='utf-8') as f:
        f.write(text)
    os.replace(tmp, path)


def incendium_type(root):
    import zipfile
    jar = next(f for f in os.listdir(os.path.join(root, 'mods')) if f.lower().startswith('incendium'))
    return json.loads(zipfile.ZipFile(os.path.join(root, 'mods', jar)).read('data/minecraft/dimension_type/the_nether.json'))


def prepare(base_root, out, run):
    dest = os.path.join(out, run)
    if os.path.isdir(dest):
        shutil.rmtree(dest)
    subprocess.run(['cp', '-al', base_root, dest], check=True)
    for world in ('releasecheck', 'world'):
        if os.path.exists(os.path.join(dest, world)):
            shutil.rmtree(os.path.join(dest, world))
    if os.path.exists(os.path.join(dest, 'release_check_server.log')):
        os.remove(os.path.join(dest, 'release_check_server.log'))
    if run == 'fix':
        t = incendium_type(dest)
        t['logical_height'] = 128
        p = os.path.join(dest, FIX_PACK_FILE)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        replace(p, json.dumps(t, indent=2) + '\n')
        ec = os.path.join(dest, 'config', 'EssentialCommands.properties')
        replace(ec, re.sub(r'(?m)^enable_repair=false$', 'enable_repair=true', open(ec, encoding='utf-8').read()))
    log(f'{run}: {dest}')
    return dest


def build_old_roof(srv):
    """Netherrack 1-122, bedrock 123-127, air 128-191 over x/z -24..24 (fill takes at most 32768 blocks)."""
    def fill(y1, y2, block):
        for y in range(y1, y2 + 1, 13):
            top = min(y + 12, y2)
            m = srv.ask(f'execute in minecraft:the_nether run fill -24 {y} -24 24 {top} 24 {block}',
                        re.compile(r'(?i)successfully filled \d+|no blocks were filled|too many blocks in the specified area|that position is not loaded'), 120)
            if not m or 'filled' not in m.group(0).lower():
                return f'fill {y}-{top} {block}: {m.group(0) if m else "no answer"}'
        return None
    srv.ask('execute in minecraft:the_nether run forceload add -32 -32 32 32', re.compile(r'(?i)marked|chunk'), 120)
    for args in ((1, 122, 'minecraft:netherrack'), (123, 127, 'minecraft:bedrock'), (128, 191, 'minecraft:air')):
        err = fill(*args)
        if err:
            return err
    return None


def run_scene(root, run):
    srv = rc.Server(root)
    srv.start(xmx='5G')
    done = srv.wait(re.compile(r'\]: Done \(([\d.]+)s\)'), 900)
    log(f'{run}: server', f'Done in {done.group(1)} s' if done else 'did not start')
    facts = {'started': bool(done)}
    if not done:
        srv.stop()
        return facts, srv.text()
    facts['old_roof'] = build_old_roof(srv) or 'built'
    log(f'{run}: old roof:', facts['old_roof'])
    srv.ask('forceload add 0 0 0 0', re.compile(r'(?i)marked|chunk'), 60)
    srv.ask('fill 0 100 0 3 104 0 minecraft:obsidian', re.compile(r'(?i)filled'), 30)
    srv.ask('fill 1 101 0 2 103 0 minecraft:nether_portal[axis=x]', re.compile(r'(?i)filled'), 30)
    srv.ask('summon minecraft:pig 1.5 101 0.5', re.compile(r'(?i)summoned'), 30)
    time.sleep(10)
    m = srv.ask('execute in minecraft:the_nether positioned 0 100 0 run locate poi minecraft:nether_portal',
                re.compile(r'(?i)nearest minecraft:nether_portal is at \[(-?\d+), [^,]+, (-?\d+)\]|could not find'), 120)
    facts['nether_portal_xz'] = [int(m.group(1)), int(m.group(2))] if m and m.group(1) else None

    def portal_blocks(y1, y2):
        """Portal blocks in the Nether within 16 blocks of 0/0 between y1 and y2 (counted by removing them)."""
        total = 0
        for y in range(y1, y2 + 1, 30):
            top = min(y + 29, y2)
            r = srv.ask(f'execute in minecraft:the_nether run fill -16 {y} -16 16 {top} 16 minecraft:air replace minecraft:nether_portal',
                        re.compile(r'(?i)successfully filled (\d+)|no blocks were filled'), 60)
            total += int(r.group(1)) if r and r.group(1) else 0
        return total
    facts['portal_blocks_on_roof'] = portal_blocks(128, 191)
    facts['portal_blocks_below_roof'] = portal_blocks(1, 122)
    log(f'{run}: Nether portal near', facts['nether_portal_xz'], '| portal blocks y 128-191:', facts['portal_blocks_on_roof'],
        '| y 1-122:', facts['portal_blocks_below_roof'])
    pig = srv.ask('execute in minecraft:the_nether if entity @e[type=minecraft:pig,x=0,y=100,z=0,distance=..64]',
                  re.compile(r'(?i)test passed|test failed'), 30)
    facts['pig_in_nether'] = bool(pig and 'passed' in pig.group(0).lower())
    log(f'{run}: pig in the Nether:', facts['pig_in_nether'])
    # /repair of Essential Commands: registered only with enable_repair=true
    h = srv.ask('help repair', re.compile(r'(?i)system chat: (/repair.*|unknown command or insufficient permissions)'), 30)
    facts['repair_command'] = h.group(1)[:120] if h else None
    # the vanilla repair: item modify with an inline set_damage modifier
    srv.ask('setblock 5 100 5 minecraft:chest', re.compile(r'(?i)changed the block|could not set'), 30)
    srv.ask('item replace block 5 100 5 container.0 with minecraft:diamond_pickaxe[minecraft:damage=1000]',
            re.compile(r'(?i)replaced the slot|no container|no targets|incorrect argument|unknown item'), 30)
    srv.ask('item modify block 5 100 5 container.0 {type:"minecraft:set_damage",damage:1.0}',
            re.compile(r'(?i)applied modifier|modified|incorrect argument|unknown|malformed|expected'), 30)
    d = srv.ask('data get block 5 100 5 Items[0]', re.compile(r'(?i)has the following block data: (.*)|found no elements'), 30)
    facts['repaired_item'] = d.group(0)[-200:] if d else None
    srv.stop()
    return facts, srv.text()


def check(run, facts):
    checks = []

    def add(name, ok, detail=''):
        checks.append({'check': name, 'ok': bool(ok), 'detail': str(detail)})
        log(f'  [{run}] {"PASS" if ok else "FAIL"} {name}', detail)
    on, below = facts.get('portal_blocks_on_roof') or 0, facts.get('portal_blocks_below_roof') or 0
    p = f'portal near {facts.get("nether_portal_xz")}, blocks on the roof {on}, below {below}'
    add('server started', facts.get('started'))
    add('old roof built', facts.get('old_roof') == 'built', facts.get('old_roof'))
    add('the pig went to the Nether and a portal was built there', facts.get('pig_in_nether') and on + below > 0, p)
    if run == 'default':
        add('bug reproduced: the new portal stands on the old roof (y >= 128)', on > 0 and below == 0, p)
        add('/repair is off (pack default)', facts.get('repair_command') and 'unknown' in facts['repair_command'].lower(),
            facts.get('repair_command'))
    else:
        add('fixed: the new portal is below the roof (y <= 122)', below > 0 and on == 0, p)
        add('/repair is registered with enable_repair=true', facts.get('repair_command')
            and facts['repair_command'].lower().startswith('/repair'), facts.get('repair_command'))
    item = facts.get('repaired_item') or ''
    add('vanilla repair: item modify set_damage 1.0 leaves no damage', item and 'damage' not in item.split('components', 1)[-1],
        item)
    return checks


def main(argv):
    if len(argv) < 3:
        sys.exit(__doc__)
    server_zip, out = argv[1:3]
    runs = argv[3:] or ['default', 'fix']
    os.makedirs(out, exist_ok=True)
    base = os.path.join(out, 'base')
    if not os.path.isdir(base):
        rc.prepare_server(server_zip, base, log)
    roots = [d for d in os.listdir(base) if os.path.isdir(os.path.join(base, d))]
    base_root = os.path.join(base, roots[0]) if len(roots) == 1 else base
    report, ok = {'runs': {}}, True
    for run in runs:
        root = prepare(base_root, out, run)
        facts, _ = run_scene(root, run)
        checks = check(run, facts)
        ok &= all(c['ok'] for c in checks)
        report['runs'][run] = {'facts': facts, 'checks': checks}
    report['ok'] = ok
    json.dump(report, open(os.path.join(out, 'nether_report.json'), 'w'), indent=2)
    n = sum(len(r['checks']) for r in report['runs'].values())
    p = sum(c['ok'] for r in report['runs'].values() for c in r['checks'])
    log(f'RESULT {p}/{n}', 'PASS' if ok else 'FAIL')
    sys.exit(0 if ok else 1)


if __name__ == '__main__':
    main(sys.argv)
