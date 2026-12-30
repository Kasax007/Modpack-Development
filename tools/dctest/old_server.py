"""old_server.py: a player who has the new pack joins a server that still runs the previous version.

python3 old_server.py --old-server-zip OLD_SERVER.zip --client-zip NEW_CLIENT.zip --jars DIR --out NEW_DIR --lock FILE

Between the upload of a version and the update of a server the two versions meet. The registry sync of Fabric refuses a
client that lacks a block or an item. It does not notice when a block has another number of states: then every block behind
it shows up as a different one (Beach Craft 3.4.17, 24.12.2026). The test places up to 12 blocks of every mod of the old
server in rows high above the ground, lets the real client join, compares what it sees and opens the quest book. Then the
player leaves the server and makes an own world: there everything must be as if the server had never been.
--blocks N changes the 12, --also BLOCK,BLOCK adds blocks, --own FILE is a plan (NewMods) for the own world.

The other way round, a player who still has the previous version on a server that is already updated: --old-server-zip gets
the new server pack, --client-zip and --jars the previous client, and --mods-json the pack/mods.json of that version
(git show COMMIT:pack/mods.json), because the current one names the new jars. A client that lacks a jar tests nothing: the
test stops at once then."""
import argparse, collections, fcntl, gzip, json, os, re, sys, time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import release_check as R

SKIP = re.compile(r'portal|gateway|moving_piston|command_block|structure_block|jigsaw|test_|:air$|_air$|void|spawner|barrier|:light$')
SIDE, FLOOR = 40, 230   # rows of 40 blocks, one free block between two


def choose(registry, count):
    """Up to count blocks of every mod, spread over its list, always with the first and the last one."""
    mods = collections.defaultdict(list)
    for block in sorted(registry):
        if not SKIP.search(block):
            mods[block.split(':')[0]].append(block)
    out = []
    for blocks in mods.values():
        n = min(count, len(blocks))
        out += [blocks[round(i * (len(blocks) - 1) / max(1, n - 1))] for i in range(n)]
    return list(dict.fromkeys(out))


def main():
    p = argparse.ArgumentParser()
    for name in ('old-server-zip', 'client-zip', 'jars', 'out', 'lock', 'registry'):
        p.add_argument('--' + name, required=True)
    p.add_argument('--blocks', type=int, default=12)
    p.add_argument('--also', default='')
    p.add_argument('--own')
    p.add_argument('--mods-json')
    a = p.parse_args()
    a.out = os.path.abspath(a.out)
    os.makedirs(a.out)
    t0 = time.time()

    def log(s):
        print(f'{int(time.time() - t0):5d} s {s}', flush=True)

    blocks = choose(json.load(gzip.open(a.registry))['block'], a.blocks) + [b for b in a.also.split(',') if b]
    spots = [(2 * (i % SIDE) - SIDE, FLOOR + 2 * (i // SIDE // SIDE), 2 * (i // SIDE % SIDE) - SIDE, b) for i, b in enumerate(blocks)]
    seen = os.path.join(a.out, 'blocks.txt')
    open(seen, 'w').write(''.join(f'{x} {y} {z} {b}\n' for x, y, z, b in spots))
    root = R.prepare_server(a.old_server_zip, os.path.join(a.out, 'server'), log)
    pack = os.path.join(root, 'releasecheck', 'datapacks', 'old_server')
    os.makedirs(os.path.join(pack, 'data', 'old_server', 'function'))
    json.dump({'pack': {'description': 'old_server.py', 'min_format': [107, 1], 'max_format': 999}}, open(os.path.join(pack, 'pack.mcmeta'), 'w'))
    open(os.path.join(pack, 'data', 'old_server', 'function', 'place.mcfunction'), 'w').write(
        ''.join(f'setblock {x} {y} {z} {b} strict\n' for x, y, z, b in spots) + 'say all blocks are placed\n')
    plan = os.path.join(a.out, 'plan.json')
    steps = [{'c': 'gamemode spectator @s', 't': 20}, {'c': f'tp @s 0.5 {FLOOR + 14} 0.5 0 90', 't': 100}, {'drawn': 1}, {'w': 60},
             {'seen': seen, 'name': 'every block of the old server is seen as it is'}, {'hud': False}, {'shot': 'old_server', 't': 20},
             {'key': 13, 't': 40}, {'screen': 'QuestBookScreen', 'name': 'the quest book opens'}, {'shot': 'old_server_book'}, {'esc': 1}]
    own = json.load(open(a.own)) if a.own else {'setup': [], 'tests': []}
    own['tests'].insert(0, {'mod': 'own world afterwards', 'steps': [{'numbers': 1, 'name': 'every state of every block has its number'}]})
    json.dump({'setup': [], 'tests': [{'mod': 'old server', 'steps': steps}], 'then': own}, open(plan, 'w'))
    log(f'{len(blocks)} blocks of {len({b.split(":")[0] for b in blocks})} mods')

    with open(a.lock, 'w') as f:
        fcntl.flock(f, fcntl.LOCK_EX)
        log('lock taken')
        missing = R.prepare_client(a.jars, a.client_zip, log, a.mods_json)
        if missing:
            sys.exit(f'FAIL the client lacks {len(missing)} jars')
        server = R.Server(root)
        server.start('3G')
        try:
            up = server.wait('Done (', 900)
            log('server is up' if up else 'the server did not start')
            server.command(f'forceload add {-SIDE} {-SIDE} {SIDE} {SIDE}')
            time.sleep(20)
            server.command('tick freeze')   # else crops grow, copper weathers and leaves decay before the client looks
            placed = server.ask('function old_server:place', 'all blocks are placed', 120)
            log('blocks placed' if placed else 'the blocks were not placed')
            text = R.scene('old_server', a.out, ['-Pscene=newmods', f'-Pplan={plan}', f'-Pserver=127.0.0.1:{R.PORT}', '-Puser=' + R.USER,
                                                    '-Pnodev', '-Pxmx=5G'], log)   # 5G: the whole pack with a world of its own fills 4G
        finally:
            server.stop()
    for line in re.findall(r'\[newmods\] ((?:CHECK|RESULT).*)', text):
        log(line[:400])
    wrong = re.findall(r'\[newmods\] wrong block: (.*)', text)
    for line in wrong[:12]:
        log('wrong block: ' + line[:200])
    log(f'{len(wrong)} wrong of {len(blocks)}')
    sys.exit(0 if '[newmods] RESULT PASS' in text and placed else 1)


if __name__ == '__main__':
    main()
