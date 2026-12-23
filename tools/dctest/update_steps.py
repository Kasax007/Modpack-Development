"""update_steps.py OLD_SERVER_PACK.zip NEW_SERVER_PACK.zip --out DIR [--warm SERVER_DIR] [--lock FILE]

Do the update steps for server owners work? They stand in the README.txt of the server pack and, shorter, in the changelog
of every pack version ("How to update your server"). This check follows them to the letter on a real server, in both ways:

- new folder: the new server pack goes into a new folder; the world and the listed files are copied over;
- one folder: mods and wover-packs are deleted, the new mods, config, wover-packs and launcher go over the old ones.

Before the update the old server gets a chest with things, a sign, a scoreboard, a game rule, its own server.properties, an
operator, a whitelist and a ban. After the update all of it must still be there, and the new version must start.

--warm: a server folder that has run before; its downloaded libraries are used again (otherwise the launcher downloads them).
--lock: the build lock, so that only one game runs at a time. About 5 minutes, 5 GB of memory, 2.5 GB of disk.
If the steps in the README change, change `new_folder` or `one_folder` here as well.
"""
import argparse
import fcntl
import json
import os
import re
import shutil
import subprocess
import sys
import time
import zipfile

KEEP = ('server.properties', 'eula.txt', 'ops.json', 'whitelist.json', 'banned-players.json', 'banned-ips.json')
UUID = '00000000-0000-4000-8000-00000000000%d'
PREPARE = [
    'forceload add 0 0',
    'setblock 8 200 8 minecraft:chest{Items:[{Slot:0b,id:"minecraft:diamond",count:37},'
    '{Slot:1b,id:"techreborn:steel_ingot",count:5}]}',
    'setblock 9 200 8 minecraft:oak_sign{front_text:{messages:["before the update","","",""]}}',
    'scoreboard objectives add guide dummy',
    'scoreboard players set steps guide 42',
    'gamerule keep_inventory true',
]
LOOK = {
    'chest': 'data get block 8 200 8 Items',
    'sign': 'data get block 9 200 8 front_text.messages',
    'score': 'scoreboard players get steps guide',
    'seed': 'seed',
    'rule': 'gamerule keep_inventory',
    'whitelist': 'whitelist list',
    'bans': 'banlist players',
}
results = []


def check(ok, text):
    results.append(bool(ok))
    print('PASS' if ok else 'FAIL', text, flush=True)


def java():
    home = os.environ.get('JAVA_HOME', '')
    return os.path.join(home, 'bin', 'java') if home else 'java'


def unzip(path, folder):
    """The pack without the folder all its files are in."""
    shutil.rmtree(folder, ignore_errors=True)
    with zipfile.ZipFile(path) as z:
        z.extractall(folder + '.x')
    entries = os.listdir(folder + '.x')
    root = os.path.join(folder + '.x', entries[0]) if len(entries) == 1 else folder + '.x'
    shutil.move(root, folder)
    shutil.rmtree(folder + '.x', ignore_errors=True)


def warm(folder, source):
    """What the launcher would download, from a server that has it already."""
    if not source:
        return
    for name in ('libraries', 'versions', '.fabric', 'server.jar'):
        src, dst = os.path.join(source, name), os.path.join(folder, name)
        if os.path.isdir(src):
            shutil.copytree(src, dst, dirs_exist_ok=True)
        elif os.path.exists(src) and not os.path.exists(dst):
            shutil.copy2(src, dst)
    shutil.rmtree(os.path.join(folder, '.fabric', 'processedMods'), ignore_errors=True)


def run(folder, commands, log_path):
    """Starts the server, runs the commands (name -> command), stops it. Returns the answers by name, 'all' and 'up'."""
    env = {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS')}
    out = {}
    with open(log_path, 'w') as log:
        p = subprocess.Popen([java(), '-Xms1G', '-Xmx5G', '-jar', 'fabric-server-launch.jar', 'nogui'], cwd=folder,
                             stdin=subprocess.PIPE, stdout=log, stderr=subprocess.STDOUT, text=True, env=env)

        def text():
            with open(log_path, errors='replace') as f:
                return f.read()

        start = time.time()
        while time.time() - start < 400 and p.poll() is None and not re.search(r'Done \([\d.,]+s\)!', text()):
            time.sleep(1)
        out['up'] = bool(re.search(r'Done \([\d.,]+s\)!', text()))
        print(f'   {os.path.basename(log_path)}: {"up" if out["up"] else "NOT up"} after {time.time() - start:.0f} s', flush=True)
        if out['up']:
            time.sleep(3)
            for name, command in commands.items():
                before = len(text())
                p.stdin.write(command + '\n')
                p.stdin.flush()
                time.sleep(1.2)
                out[name] = text()[before:]
            p.stdin.write('stop\n')
            p.stdin.flush()
        try:
            p.wait(120)
        except subprocess.TimeoutExpired:
            p.kill()
            print('   killed after stop')
        out['all'] = text()
    return out


def properties(folder, **changes):
    path = os.path.join(folder, 'server.properties')
    with open(path) as f:
        text = f.read()
    for key, value in changes.items():
        key = key.replace('_', '-')
        text = re.sub(rf'(?m)^{re.escape(key)}=.*\n', '', text) + f'{key}={value}\n'
    with open(path, 'w') as f:
        f.write(text)


def write(folder, name, data):
    with open(os.path.join(folder, name), 'w') as f:
        json.dump(data, f)


def seed(out):
    m = re.search(r'Seed: \[(-?\d+)\]', out.get('seed', ''))
    return m[1] if m else None


def judge(way, folder, out, old_seed):
    check(out['up'], f'{way}: the new version starts')
    check('diamond' in out.get('chest', '') and '37' in out.get('chest', ''), f'{way}: the chest still holds its things')
    check('before the update' in out.get('sign', ''), f'{way}: the sign still has its text')
    check('42' in out.get('score', ''), f'{way}: the scoreboard kept its number')
    check(old_seed and seed(out) == old_seed, f'{way}: same world seed')
    check('true' in out.get('rule', ''), f'{way}: the game rule stayed')
    check('Guide' in out.get('whitelist', ''), f'{way}: whitelist kept')
    check('Banned' in out.get('bans', ''), f'{way}: ban list kept')
    registry = [line for line in out['all'].split('\n') if 'registr' in line.lower() and 'missing' in line.lower()]
    check(not registry, f'{way}: no missing registry entries' + ''.join('\n     ' + line[:200] for line in registry[:5]))
    with open(os.path.join(folder, 'server.properties')) as f:
        text = f.read()
    check('motd=My own server' in text and 'max-players=7' in text, f'{way}: own server.properties kept')
    with open(os.path.join(folder, 'ops.json')) as f:
        check(any(o['name'] == 'Guide' for o in json.load(f)), f'{way}: operators kept')


def old_server(pack, folder, source):
    unzip(pack, folder)
    warm(folder, source)
    with open(os.path.join(folder, 'eula.txt'), 'w') as f:
        f.write('eula=true\n')
    properties(folder, online_mode='false', server_port='25599', motd='My own server', max_players='7', white_list='true',
               level_seed='4711')
    write(folder, 'whitelist.json', [{'uuid': UUID % 1, 'name': 'Guide'}])
    write(folder, 'ops.json', [{'uuid': UUID % 1, 'name': 'Guide', 'level': 4, 'bypassesPlayerLimit': False}])
    write(folder, 'banned-players.json', [{'uuid': UUID % 2, 'name': 'Banned', 'created': '2026-12-01 00:00:00 +0000',
                                           'source': 'Server', 'expires': 'forever', 'reason': 'test'}])
    write(folder, 'banned-ips.json', [])


def new_folder(pack, old, folder, source):
    """README: 'Unzip the new server pack into a new, empty folder' and 'Copy these from the old folder into the new one'."""
    unzip(pack, folder)
    warm(folder, source)
    shutil.rmtree(os.path.join(folder, 'world'), ignore_errors=True)
    shutil.copytree(os.path.join(old, 'world'), os.path.join(folder, 'world'))
    for name in KEEP:
        shutil.copy2(os.path.join(old, name), os.path.join(folder, name))


def one_folder(pack, folder):
    """README: servers with only one folder."""
    for name in ('mods', 'wover-packs'):
        shutil.rmtree(os.path.join(folder, name))
    new = folder + '.new'
    unzip(pack, new)
    for name in ('mods', 'config', 'wover-packs'):
        shutil.copytree(os.path.join(new, name), os.path.join(folder, name), dirs_exist_ok=True)
    shutil.copy2(os.path.join(new, 'fabric-server-launch.jar'), os.path.join(folder, 'fabric-server-launch.jar'))
    shutil.rmtree(new)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('old')
    ap.add_argument('new')
    ap.add_argument('--out', required=True)
    ap.add_argument('--warm')
    ap.add_argument('--lock')
    a = ap.parse_args()
    out = os.path.abspath(a.out)
    os.makedirs(out, exist_ok=True)
    lock = open(a.lock, 'w') if a.lock else None
    if lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
    old, new = os.path.join(out, 'old'), os.path.join(out, 'new')
    old_server(a.old, old, a.warm)
    before = run(old, {**{f'p{i}': c for i, c in enumerate(PREPARE)}, **LOOK}, os.path.join(out, '1_old.log'))
    check(before['up'] and 'diamond' in before.get('chest', ''), 'the old version starts and holds the test things')
    new_folder(a.new, old, new, a.warm)
    judge('new folder', new, run(new, LOOK, os.path.join(out, '2_new_folder.log')), seed(before))
    shutil.rmtree(new)
    one_folder(a.new, old)
    judge('one folder', old, run(old, LOOK, os.path.join(out, '3_one_folder.log')), seed(before))
    shutil.rmtree(old)
    print(f'{sum(results)} of {len(results)} PASS')
    sys.exit(0 if all(results) else 1)


if __name__ == '__main__':
    main()
