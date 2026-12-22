"""continuity.py - does an update keep what players and server owners have? Part of the release check.

What a release is gets written down when it is checked (its "baseline": release.json, registry.json.gz, canary.tar.gz,
keys.json, options.txt) and the next release is compared against it:
  - quest book: every chapter, quest, task and reward id of the last release is still there (progress, completed quests
    and claimed rewards are stored under these ids), client and server pack carry the same quest book, and every item,
    mob, place and advancement a quest names exists in the game;
  - no user files in the client overrides (options, servers, saves, waypoints, ...) and no world or player files in
    the server pack: an update would overwrite them;
  - no mod of the last release is gone (its blocks and items would vanish from the worlds);
  - registries (from the game, see RegDump): no item, block, mob, block entity, enchantment, effect, potion,
    profession, biome, structure or dimension of the last release is gone;
  - the canary world (built by the last release's server pack: one of every block, every item in chests, quests done)
    loads in the new server pack with nothing missing.
  - key bindings (from the game, see KeyDump): on a new installation and on an update from the last release's
    options.txt the pack's key migrations ran, every other key is kept, and no key gets a second binding.
Ids that may go (a removed mod, a reworked quest) are listed with their reason in continuity_allow.json.

  python3 continuity.py facts CLIENT.zip SERVER.zip OUT.json     write the facts of a release
  python3 continuity.py compare PREV.json NEW.json [ALLOW.json]  compare two releases (static part)
"""
import gzip, hashlib, io, json, os, re, sys, zipfile


def read_json(path):
    with open(path, encoding='utf-8') as f:
        return json.load(f)


def read_text(path):
    with open(path, encoding='utf-8', errors='replace') as f:
        return f.read()


HERE = os.path.dirname(os.path.abspath(__file__))
ALLOW = os.path.join(HERE, 'continuity_allow.json')

# Files that belong to the player: shipped in the client overrides, an update would overwrite them.
USER_FILES = [
    (r'^options\.txt$', 'game options and key bindings'),
    (r'^optionsof\.txt$', 'OptiFine options'),
    (r'^optionsshaders\.txt$', 'shader options'),
    (r'^servers\.dat(_old)?$', 'the server list'),
    (r'^config/iris\.properties$', 'shader choice of the player'),
    (r'^saves/', 'worlds'),
    (r'^(screenshots|logs|crash-reports|backups)/', 'screenshots, logs or backups'),
    (r'^(xaero|XaeroWaypoints|XaeroWorldMap)/', 'Xaero waypoints and maps'),
    (r'^journeymap/data/', 'JourneyMap data'),
    (r'^schematics/', 'schematics'),
    (r'(^|/)(usercache|usernamecache)\.json$', 'player caches'),
    (r'^config/questsicons-pinned\.txt$', 'pinned quests'),
    (r'^config/questsicons/client\.json$', 'quest book settings of the player (theme)'),
    (r'^config/questsicons/applied_key_migrations\.txt$', 'key migrations that already ran for this player (Quest Icons 1.3.8)'),
    (r'^config/jei/world/', 'JEI bookmarks'),
    (r'^config/emi/(favorites|history)', 'EMI favorites'),
    (r'^local/', 'per-player data'),
]
# Files that belong to the server owner: in the server pack, unzipping it over a server would overwrite them.
SERVER_FILES = [
    (r'(^|/)level\.dat(_old)?$', 'a world'),
    (r'(^|/)(region|playerdata|players|dimensions|DIM-?1|DIM1)/', 'world data'),
    (r'(^|/)(ops|whitelist|banned-players|banned-ips|usercache)\.json$', 'players, ops, bans or the whitelist'),
    (r'(^|/)(logs|crash-reports|world)/', 'logs or a world'),
    (r'(^|/)ledger\.sqlite$', 'the Ledger database'),
]
# Keys in quest tasks and rewards that name ids, and the registry they must be in.
QUEST_REFS = {'item': 'item', 'icon': 'item', 'id': 'item', 'entity': 'entity', 'advancement': 'advancement',
              'structure': 'structure', 'biome': 'biome', 'dimension': 'dimension', 'observe': 'observe'}
OWN_TITLES = {'690531': 'Quest Icons', '1010922': 'Beach Craft', '1758309': 'Tamacraft'}
REGISTRY_KINDS = ('item', 'block', 'entity', 'block_entity_type', 'enchantment', 'mob_effect', 'potion',
                  'villager_profession', 'biome', 'structure', 'dimension')


# ---------------------------------------------------------------------------------------------------- SNBT (quests)
_BARE = re.compile(r'[^\s,:\[\]{}"\']+')
_NUM = re.compile(r'^[-+]?(\d+\.?\d*|\.\d+)([eE][-+]?\d+)?[bBsSlLfFdD]?$')


def snbt(text):
    """A tolerant reader for the quest files (FTB-style SNBT): dicts, lists, strings, numbers, true/false."""
    pos = 0
    n = len(text)

    def skip():
        nonlocal pos
        while pos < n:
            c = text[pos]
            if c in ' \t\r\n,;':
                pos += 1
            elif c == '/' and text.startswith('//', pos):
                while pos < n and text[pos] != '\n':
                    pos += 1
            else:
                break

    def string():
        nonlocal pos
        q = text[pos]
        pos += 1
        out = []
        while text[pos] != q:
            if text[pos] == '\\':
                pos += 1
                out.append({'n': '\n', 't': '\t'}.get(text[pos], text[pos]))
            else:
                out.append(text[pos])
            pos += 1
        pos += 1
        return ''.join(out)

    def value():
        nonlocal pos
        skip()
        c = text[pos]
        if c == '{':
            pos += 1
            d = {}
            while True:
                skip()
                if text[pos] == '}':
                    pos += 1
                    return d
                k = string() if text[pos] in '"\'' else bare()
                skip()
                if text[pos] != ':':
                    raise ValueError(f'expected ":" at {pos}: {text[pos:pos + 40]!r}')
                pos += 1
                d[k] = value()
        if c == '[':
            pos += 1
            if re.match(r'[BIL];', text[pos:pos + 2]):
                pos += 2
            items = []
            while True:
                skip()
                if text[pos] == ']':
                    pos += 1
                    return items
                items.append(value())
        if c in '"\'':
            return string()
        tok = bare()
        if tok in ('true', 'false'):
            return tok == 'true'
        if _NUM.match(tok):
            t = tok.rstrip('bBsSlLfFdD')
            try:
                return float(t) if any(ch in t for ch in '.eE') or tok[-1] in 'fFdD' else int(t)
            except ValueError:
                return tok
        return tok

    def bare():
        nonlocal pos
        m = _BARE.match(text, pos)
        if not m:
            raise ValueError(f'unexpected {text[pos:pos + 40]!r} at {pos}')
        pos = m.end()
        return m.group(0)

    v = value()
    return v


def quest_book(files):
    """files: {relative path under questsicons/quests: text}. Returns the ids and references of the book."""
    chapters, quests, tasks, rewards = {}, {}, {}, {}
    refs = {}

    def collect(obj, where):
        if isinstance(obj, dict):
            for k, v in obj.items():
                if k in QUEST_REFS and isinstance(v, str) and re.fullmatch(r'#?[a-z0-9_.\-]+:[a-z0-9_./\-]+', v):
                    refs.setdefault(QUEST_REFS[k], {}).setdefault(v, where)
                else:
                    collect(v, where)
        elif isinstance(obj, list):
            for v in obj:
                collect(v, where)

    for path, text in sorted(files.items()):
        if not path.startswith('chapters/'):
            if path.startswith('reward_tables/'):
                collect(snbt(text), path)
            continue
        ch = snbt(text)
        cname = ch.get('filename', path)
        chapters[str(ch.get('id'))] = cname
        for q in ch.get('quests', []):
            qid = str(q.get('id'))
            quests[qid] = f"{cname}: {strip_colors(q.get('title', ''))}".strip()
            for t in q.get('tasks', []):
                tasks[str(t.get('id'))] = qid
                collect(t, f'{cname}/{qid}')
            for r in q.get('rewards', []):
                rewards[str(r.get('id'))] = qid
                collect(r, f'{cname}/{qid}')
            if 'icon' in q:
                collect({'icon': q['icon']}, f'{cname}/{qid}')
    return {'chapters': chapters, 'quests': quests, 'tasks': tasks, 'rewards': rewards,
            'refs': {k: dict(sorted(v.items())) for k, v in refs.items()},
            'count': {'chapters': len(chapters), 'quests': len(quests)}}


def strip_colors(s):
    return re.sub(r'&[0-9a-fk-or]', '', s) if isinstance(s, str) else ''


# ---------------------------------------------------------------------------------------------------- release facts
def _sha1(b):
    return hashlib.sha1(b).hexdigest()[:16]


def mod_info(data):
    """(mod id, version, environment) of a jar given as bytes."""
    try:
        z = zipfile.ZipFile(io.BytesIO(data))
        f = json.loads(z.read('fabric.mod.json').decode('utf-8', 'replace'), strict=False)
        return f.get('id'), str(f.get('version', '')), f.get('environment', '*')
    except Exception:
        return None, '', '*'


def facts(client_zip, server_zip, mods_json=None):
    """Everything about a release that the next one is compared against."""
    out = {}
    z = zipfile.ZipFile(client_zip)
    man = json.loads(z.read('manifest.json'))
    titles = {}
    if mods_json and os.path.exists(mods_json):
        mj = read_json(mods_json)
        mj = mj if isinstance(mj, list) else mj.get('mods', mj)
        titles = {str(m['projectID']): m.get('title', m.get('file', '')) for m in mj}
    titles.update(OWN_TITLES)
    over = {}
    quests_c = {}
    for n in z.namelist():
        if n.startswith('overrides/') and not n.endswith('/'):
            rel = n[len('overrides/'):]
            data = z.read(n)
            over[rel] = _sha1(data)
            if rel.startswith('config/questsicons/quests/'):
                quests_c[rel[len('config/questsicons/quests/'):]] = data.decode('utf-8', 'replace')
    out['version'] = man.get('version', '')
    out['client'] = {
        'name': man.get('name', ''), 'minecraft': man.get('minecraft', {}).get('version', ''),
        'loader': ','.join(l['id'] for l in man.get('minecraft', {}).get('modLoaders', [])),
        'files': {str(f['projectID']): f['fileID'] for f in man['files']},
        'titles': {str(f['projectID']): titles.get(str(f['projectID']), '') for f in man['files']},
        'overrides': dict(sorted(over.items())),
        'all_files': sorted(n for n in z.namelist() if not n.endswith('/')),
    }
    s = zipfile.ZipFile(server_zip)
    names = [n for n in s.namelist() if not n.endswith('/')]
    roots = {n.split('/')[0] for n in s.namelist()}
    root = roots.pop() if len(roots) == 1 else ''
    mods, files, quests_s = {}, {}, {}
    for n in names:
        rel = n[len(root) + 1:] if root else n
        if rel.startswith('mods/') and rel.endswith('.jar'):
            mid, ver, env = mod_info(s.read(n))
            mods[mid or rel] = {'version': ver, 'jar': rel[len('mods/'):]}
        else:
            data = s.read(n)
            files[rel] = _sha1(data)
            if rel.startswith('config/questsicons/quests/'):
                quests_s[rel[len('config/questsicons/quests/'):]] = data.decode('utf-8', 'replace')
    out['server'] = {'root': root, 'mods': dict(sorted(mods.items())), 'files': dict(sorted(files.items())),
                     'all_files': sorted(n[len(root) + 1:] if root else n for n in names)}
    out['quests'] = quest_book(quests_c)
    out['quests_server_same'] = {k: _sha1(v.encode()) for k, v in quests_c.items()} == \
                                {k: _sha1(v.encode()) for k, v in quests_s.items()}
    return out


# ---------------------------------------------------------------------------------------------------- comparisons
def load_allow(path=ALLOW):
    if path and os.path.exists(path):
        a = read_json(path)
        return {k: v for k, v in a.items() if not k.startswith('_')}
    return {}


def _allowed(allow, kind, key):
    """continuity_allow.json: {"quest_ids": {id: reason}, "mods": {project id or mod id: reason},
    "registry": {"block:mod:id" or "block:mod:*" or "*:mod:*": reason}, "keys": {key or binding name: reason}}."""
    table = allow.get(kind, {})
    if key in table:
        return table[key]
    if kind == 'registry':
        k, _, rid = key.partition(':')
        ns = rid.split(':', 1)[0]
        for pattern in (f'{k}:{ns}:*', f'*:{ns}:*'):
            if pattern in table:
                return table[pattern]
    return None


def check(name, ok, details, group='continuity'):
    return {'group': group, 'check': name, 'ok': bool(ok), 'details': details}


def _short(items, n=12):
    items = list(items)
    return ', '.join(items[:n]) + (f' (+{len(items) - n} more)' if len(items) > n else '')


def static_checks(new, prev=None, allow=None):
    """Checks on one release, and against the previous one when given. Returns (checks, info lines)."""
    allow = allow if allow is not None else load_allow()
    checks, info = [], []
    v = new['version']
    root = new['server']['root']
    checks.append(check('client and server pack have the same version', v and v in root,
                        f'client {v!r}, server folder {root!r}', 'release files'))
    checks.append(check('client and server pack carry the same quest book', new['quests_server_same'],
                        f"{new['quests']['count']['chapters']} chapters, {new['quests']['count']['quests']} quests",
                        'release files'))
    shared = sorted(set(new['client']['overrides']) & set(new['server']['files']))
    differ = [f for f in shared if new['client']['overrides'][f] != new['server']['files'][f]]
    checks.append(check('config files in both packs are the same', not differ,
                        f'{len(shared)} shared files' + (f', different: {_short(differ)}' if differ else ''), 'release files'))
    bad = [(f, why) for f in new['client']['all_files'] if f.startswith('overrides/')
           for pat, why in USER_FILES if re.search(pat, f[len('overrides/'):])]
    checks.append(check('no player files in the client pack (an update would overwrite them)', not bad,
                        '; '.join(f'{f} ({why})' for f, why in bad[:8]) or 'none', 'release files'))
    bad = [(f, why) for f in new['server']['all_files'] for pat, why in SERVER_FILES if re.search(pat, f)]
    checks.append(check('no world or player files in the server pack', not bad,
                        '; '.join(f'{f} ({why})' for f, why in bad[:8]) or 'none', 'release files'))
    if not prev:
        return checks, info
    pv = prev['version']
    # quest book: ids of the last release
    lost = {}
    for kind, label in (('chapters', 'chapter'), ('quests', 'quest'), ('tasks', 'task')):
        for qid, what in prev['quests'][kind].items():
            if qid not in new['quests'][kind] and not _allowed(allow, 'quest_ids', qid):
                lost[qid] = f'{label} {qid} ({what})' if kind != 'tasks' else \
                    f"task {qid} of quest {what} ({prev['quests']['quests'].get(what, '?')})"
    checks.append(check(f'quest progress of {pv} is kept (no chapter, quest or task id gone)', not lost,
                        f"{len(prev['quests']['quests'])} quests before, {len(new['quests']['quests'])} now"
                        + (f'; gone: {_short(lost.values(), 6)}' if lost else '')))
    gone = [f"reward {r} of quest {q} ({prev['quests']['quests'].get(q, '?')})"
            for r, q in prev['quests']['rewards'].items()
            if r not in new['quests']['rewards'] and not _allowed(allow, 'quest_ids', r)]
    checks.append(check(f'claimed rewards of {pv} stay claimed (no reward id gone)', not gone,
                        f"{len(prev['quests']['rewards'])} rewards before" + (f'; gone: {_short(gone, 6)}' if gone else '')))
    added = len(set(new['quests']['quests']) - set(prev['quests']['quests']))
    if added:
        info.append(f'quest book: {added} new quests')
    # mods
    pf, nf = prev['client']['files'], new['client']['files']
    gone = [p for p in pf if p not in nf and not _allowed(allow, 'mods', p)]
    titles = {**prev['client'].get('titles', {}), **new['client'].get('titles', {})}
    checks.append(check(f'no mod of {pv} is gone (client pack)', not gone,
                        f'{len(pf)} mods before, {len(nf)} now'
                        + (f"; gone: {_short(f'{titles.get(p) or p}' for p in gone)}" if gone else '')))
    pm, nm = prev['server']['mods'], new['server']['mods']
    gone = [m for m in pm if m not in nm and not _allowed(allow, 'mods', m)]
    checks.append(check(f'no mod of {pv} is gone (server pack)', not gone,
                        f'{len(pm)} mods before, {len(nm)} now' + (f'; gone: {_short(gone)}' if gone else '')))
    up = [f"{titles.get(p) or p}" for p in nf if p in pf and nf[p] != pf[p]]
    new_mods = [f"{titles.get(p) or p}" for p in nf if p not in pf]
    if new_mods:
        info.append(f'mods added: {_short(new_mods, 30)}')
    if up:
        info.append(f'mods updated: {_short(up, 30)}')
    sv = [f"{m} {pm[m]['version']} -> {nm[m]['version']}" for m in nm if m in pm and nm[m]['version'] != pm[m]['version']]
    if sv:
        info.append(f'server pack mod versions changed: {_short(sv, 30)}')
    for label, a, b in (('client overrides', prev['client']['overrides'], new['client']['overrides']),
                        ('server pack files', prev['server']['files'], new['server']['files'])):
        changed = [f for f in b if f in a and a[f] != b[f]]
        plus = [f for f in b if f not in a]
        minus = [f for f in a if f not in b]
        if changed or plus or minus:
            info.append(f'{label}: changed {_short(changed, 20) or "-"}; added {_short(plus, 20) or "-"}; '
                        f'removed {_short(minus, 20) or "-"}')
    return checks, info


def quest_refs(book, reg):
    """Every id the quest book names exists in the game (registry dump of the running pack)."""
    items = set(reg['items'])
    tags = {k: set(v) for k, v in reg.get('tags', {}).items()}
    sets = {'item': items, 'entity': set(reg.get('entity', [])), 'advancement': set(reg.get('advancement', [])),
            'structure': set(reg.get('structure', [])), 'biome': set(reg.get('biome', [])),
            'dimension': set(reg.get('dimension', []))}
    tagsets = {'item': tags.get('item', set()), 'structure': tags.get('worldgen/structure', set()),
               'biome': tags.get('worldgen/biome', set()), 'entity': tags.get('entity_type', set())}
    blocks = set(reg.get('block', []))
    missing = []
    total = 0
    for kind, ids in book['refs'].items():
        for rid, where in ids.items():
            total += 1
            if kind == 'observe':
                ok = rid in items or rid in blocks or rid in sets['entity'] or rid.lstrip('#') in tags.get('block', set())
            elif rid.startswith('#'):
                ok = rid[1:] in tagsets.get(kind, set())
            else:
                ok = rid in sets.get(kind, set())
            if not ok:
                missing.append(f'{kind} {rid} ({where})')
    return check('every item, mob, place and advancement the quest book names exists in the game', not missing,
                 f'{total} ids' + (f'; missing: {_short(missing, 8)}' if missing else ''), 'quest book')


def registry_checks(prev, new, prev_version, allow=None):
    allow = allow if allow is not None else load_allow()
    checks, info = [], []
    for kind in REGISTRY_KINDS:
        key = 'items' if kind == 'item' else kind
        if key not in prev or key not in new:
            continue
        a, b = set(prev[key]), set(new[key])
        gone = sorted(x for x in a - b if not _allowed(allow, 'registry', f'{kind}:{x}'))
        checks.append(check(f'no {kind.replace("_", " ")} of {prev_version} is gone', not gone,
                            f'{len(a)} before, {len(b)} now' + (f'; gone: {_short(gone)}' if gone else ''), 'registries'))
        if b - a:
            info.append(f'{kind}: {len(b - a)} new ({_short(sorted(b - a), 8)})')
    return checks, info


# ---------------------------------------------------------------------------------------------------- key bindings
UNBOUND = 'key.keyboard.unknown'


def key_migrations(client_zip):
    """The key migrations the pack ships ("key_migrations" in config/questsicons/pack_options.json, Quest Icons 1.3.8+)."""
    try:
        data = json.loads(zipfile.ZipFile(client_zip).read('overrides/config/questsicons/pack_options.json'))
    except (KeyError, ValueError):
        return []
    return [m for m in data.get('key_migrations', []) if isinstance(m, dict) and m.get('id') and isinstance(m.get('keys'), dict)]


def default_servers(client_zip):
    """The servers the pack puts into the multiplayer list ("default_servers" in pack_options.json, Quest Icons 1.3.8+)."""
    try:
        data = json.loads(zipfile.ZipFile(client_zip).read('overrides/config/questsicons/pack_options.json'))
    except (KeyError, ValueError):
        return []
    return [s for s in data.get('default_servers', []) if isinstance(s, dict) and s.get('id') and s.get('address')]


def same_address(a, b):
    """Two server addresses the game treats as one: case, a trailing dot and the default port 25565 do not count."""
    def norm(x):
        x = x.strip().lower()
        host, port = x, ''
        if x.count(':') == 1 or (x.startswith('[') and ']:' in x):
            host, _, port = x.rpartition(':')
        host = host.rstrip('.')
        return host if port in ('', '25565') else f'{host}:{port}'
    return norm(a) == norm(b)


# The player's own multiplayer list for the update check (release_check.py writes it as servers.dat before the start).
PLAYER_SERVERS = [('My Server', 'my-server.example.invalid'), ('Friends', 'friends.example.invalid:25570')]


def server_checks(dump, servers, journal, player=()):
    """Quest Icons' default servers in the multiplayer list after a start: each server of the pack is listed once, at
    the top (or the bottom) as the pack says, the player's own servers (player: (name, address) in their order) are all
    still there in their order, and the journal names every entry. Without default servers in the pack: no checks."""
    if not servers:
        return []
    listed = dump.get('servers')
    if listed is None:
        return [check('the multiplayer list is in the key dump', False, 'no "servers" in the dump (old test harness?)',
                      'server list')]
    where = {s['id']: [i for i, row in enumerate(listed) if same_address(row['ip'], s['address'])] for s in servers}
    tops = [s for s in servers if s.get('position', 'top') == 'top']
    wrong = []
    for s in servers:
        at = where[s['id']]
        if len(at) != 1:
            wrong.append(f"{s['address']}: listed {len(at)} times")
        elif s in tops and at[0] >= len(tops):
            wrong.append(f"{s['address']}: at place {at[0] + 1}, not on top")
        elif s not in tops and at[0] < len(listed) - (len(servers) - len(tops)):
            wrong.append(f"{s['address']}: at place {at[0] + 1}, not at the bottom")
    text = ', '.join(f"{r['name']} ({r['ip']})" for r in listed)
    out = [check("the pack's servers are in the multiplayer list once, where the pack wants them", not wrong,
                 (_short(wrong, 4) + '; ' if wrong else '') + f'list: {text}', 'server list')]
    if player:
        mine = [(r['name'], r['ip']) for r in listed if not any(same_address(r['ip'], s['address']) for s in servers)]
        out.append(check("the player's own servers stay, in their order", mine == list(player),
                         f'before: {list(player)}; after: {mine}', 'server list'))
    missing = [s['id'] for s in servers if s['id'] not in journal]
    out.append(check('the journal names every default server (a deleted one is not added again)', not missing,
                     f'journal: {journal}' + (f'; missing: {missing}' if missing else ''), 'server list'))
    return out


def servers_dat(entries):
    """servers.dat (uncompressed NBT, as the game writes it) with these (name, address) servers, none hidden."""
    import struct

    def name(n):
        b = n.encode('utf-8')
        return struct.pack('>H', len(b)) + b

    def string(key, value):
        return b'\x08' + name(key) + name(value)

    body = b''.join(string('name', n) + string('ip', ip) + b'\x01' + name('hidden') + b'\x00' + b'\x00' for n, ip in entries)
    return b'\x0a' + name('') + b'\x09' + name('servers') + b'\x0a' + struct.pack('>i', len(entries)) + body + b'\x00'


def options_keys(path):
    """The key_<binding>:<key> lines of an options.txt."""
    keys = {}
    if path and os.path.exists(path):
        for line in read_text(path).splitlines():
            if line.startswith('key_') and ':' in line:
                name, _, key = line[4:].rpartition(':')
                keys[name] = key
    return keys


def key_conflicts(dump):
    """Keys with more than one binding outside the F3 combinations (they share keys on purpose): {key: binding names}."""
    by_key = {}
    for b in dump['bindings']:
        if not b['debug'] and b['key'] != UNBOUND:
            by_key.setdefault(b['key'], []).append(b['name'])
    return {k: sorted(v) for k, v in sorted(by_key.items()) if len(v) > 1}


def _pairs(conflicts):
    return {(k, a, b) for k, names in conflicts.items() for i, a in enumerate(names) for b in names[i + 1:]}


def _pair_text(pairs):
    return [f'{k}: {a} + {b}' for k, a, b in sorted(pairs)]


def key_checks_new(dump, migrations, prev_dump=None, prev_version=None, allow=None):
    """A new installation (no options.txt): every key migration of the pack ran, the keys it moves are where the pack
    wants them (in the game and in options.txt), and no key got a second binding that it did not have in the last
    release (continuity_allow.json "keys": {key or binding name: reason} allows the pairs on that key or with that
    binding, e.g. JEI's bindings that need a modifier key the dump does not show)."""
    allow = allow if allow is not None else load_allow()
    checks, info = [], []
    have = {b['name']: b for b in dump['bindings']}
    ids = [m['id'] for m in migrations]
    missing = [i for i in ids if i not in dump['journal']]
    # No check of dump['options_existed'] here: Fabric's client game test writes options.txt when the game creates its
    # options, so the file always exists by the time the test runs. release_check.py deletes it before this start.
    checks.append(check('every key migration of the pack ran', not missing,
                        f'pack: {ids or "none"}; journal: {dump["journal"]}', 'key bindings'))
    # a later migration may move a key again: the last one counts
    final = {name: move.get('to') for m in migrations for name, move in m['keys'].items()}
    wrong, n = [], len(final)
    for name, to in final.items():
        b = have.get(name)
        if b is None:
            wrong.append(f'{name}: no such binding in the game')
        elif b['key'] != to or b['saved'] != to:
            wrong.append(f"{name}: {b['key']} (options.txt {b['saved']}, default {b['default']}), the pack wants {to}")
    checks.append(check('the keys the pack moves are in place, also in options.txt', not wrong,
                        _short(wrong, 6) if wrong else f'{n} bindings', 'key bindings'))
    conf = key_conflicts(dump)
    if prev_dump is not None:
        fresh = _pairs(conf) - _pairs(key_conflicts(prev_dump))
        allowed = {p for p in fresh if any(_allowed(allow, 'keys', x) for x in p)}
        new_pairs = fresh - allowed
        by = sorted({x for p in allowed for x in p if _allowed(allow, 'keys', x)})
        checks.append(check(f'no key has a second binding that it did not have in {prev_version}', not new_pairs,
                            _short(_pair_text(new_pairs), 8) if new_pairs
                            else f'{len(conf)} keys with more than one binding, none of them new'
                            + (f' (continuity_allow.json allows {len(allowed)} new pairs: {_short(by, 4)})' if allowed else ''),
                            'key bindings'))
    info.append(f'key bindings, new installation: {len(dump["bindings"])}; keys with more than one binding (not F3): '
                + ('; '.join(f'{k} = {", ".join(v)}' for k, v in conf.items()) or 'none'))
    return checks, info


def key_checks_update(dump, old_keys, old_journal, migrations, new_dump, prev_version, prev_dump=None):
    """An update: a game with the last release's options.txt (and its migration journal) starts the new release.
    Bindings no migration of this update touches keep their key; a binding a migration names moves like on a new
    installation when it was still on the migration's 'from', else it keeps the player's key; no key gets a second
    binding that neither the new installation nor the last release has."""
    checks, info = [], []
    have = {b['name']: b for b in dump['bindings']}
    fresh = {b['name']: b for b in new_dump['bindings']}
    ran = [m for m in migrations if m['id'] not in old_journal]
    ids = [m['id'] for m in migrations]
    missing = [i for i in ids if i not in dump['journal']]
    checks.append(check(f'every key migration of the pack ran on the update from {prev_version}',
                        not missing and dump['options_existed'],
                        f'journal of {prev_version}: {old_journal or "none"}; now: {dump["journal"]}'
                        + ('' if dump['options_existed'] else f'; the options.txt of {prev_version} was not there'), 'key bindings'))
    touched = {name: move for m in ran for name, move in m['keys'].items()}
    changed, gone = [], []
    for name, key in old_keys.items():
        if name in touched:
            continue
        b = have.get(name)
        if b is None:
            gone.append(name)
        elif b['key'] != key:
            changed.append(f"{name}: {key} -> {b['key']}")
    checks.append(check(f'every other key binding of {prev_version} is kept', not changed,
                        _short(changed, 6) if changed else f'{len(old_keys) - len(gone)} bindings kept', 'key bindings'))
    if gone:
        info.append(f'key bindings of {prev_version} that are no longer in the game: {_short(sorted(gone), 10)}')
    wrong = []
    for name, move in touched.items():
        b, f = have.get(name), fresh.get(name)
        if b is None or f is None:
            wrong.append(f'{name}: no such binding in the game')
            continue
        steps = [m['keys'][name] for m in ran if name in m['keys']]
        old = old_keys.get(name, steps[0].get('from'))
        want = old
        for step in steps:      # one after the other, like the game runs them
            if want == step.get('from'):
                want = step.get('to')
        if b['key'] != want or b['saved'] != want:
            wrong.append(f"{name}: was {old}, now {b['key']} (options.txt {b['saved']}), expected {want}")
    checks.append(check('the keys the update moves are in place, also in options.txt', not wrong,
                        _short(wrong, 6) if wrong else f'{len(touched)} bindings', 'key bindings'))
    known = _pairs(key_conflicts(new_dump)) | (_pairs(key_conflicts(prev_dump)) if prev_dump else set())
    extra = _pairs(key_conflicts(dump)) - known
    checks.append(check('the update gives no key a second binding', not extra,
                        _short(_pair_text(extra), 8) if extra else 'same keys with more than one binding as a new installation',
                        'key bindings'))
    return checks, info


# ---------------------------------------------------------------------------------------------------- canary world
CANARY_X, CANARY_Z = 20000, 20000     # far from spawn: not loaded until the check loads it (ticks frozen first)
CANARY_BLOCK_Y, CANARY_CHEST_Y = 300, 304
SKIP_BLOCKS = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air', 'minecraft:moving_piston'}
SKIP_ITEMS = {'minecraft:air'}
# Decocraft repairs the footprint of every piece of furniture when its chunk loads (DecoFootprintRepair.onChunkLoad):
# its blocks, set one by one next to each other without their filler blocks, get fillers laid into their neighbours,
# and a sink then rests on a filler that leads back to it (StackOverflowError, or the server hangs at "Preparing spawn
# area"; release check of V1.7.1, 18.12.2026). The canary keeps their items in the chests; the registry check keeps
# their block ids.
SKIP_BLOCK_NAMESPACES = ('decocraft:',)


PROBE = 'dc_canary_probe'
PROBE_FAIL = re.compile(r'Failed to load function ' + PROBE + r':([bi])/(\d+)')
PROBE_LINE = re.compile(r'Failed to load function ' + PROBE + ':')     # expected ERROR lines of the probe
PROBE_CONTROL = f'Failed to load function {PROBE}:control'              # its id is unknown on purpose


def canary_ids(reg, skip=frozenset()):
    """The blocks and items of the canary: everything in the registry dump but air, the moving piston and skip
    ({'block:mod:id' or 'item:mod:id'}: what the server does not know, see canary_probe)."""
    blocks = [b for b in reg.get('block', []) if b not in SKIP_BLOCKS and f'block:{b}' not in skip
              and not b.startswith(SKIP_BLOCK_NAMESPACES)]
    items = [i for i in sorted(reg['items']) if i not in SKIP_ITEMS and f'item:{i}' not in skip]
    return blocks, items


def canary_probe(world_dir, reg):
    """Writes a probe data pack into a world: one function for every block and item of the canary. A function fails
    to load when the server does not know its id, and only that one (one unknown id keeps a whole function from
    loading, so the canary's build function would not load at all). The registry dump comes from the test client,
    which runs in Fabric's development environment, where some mods register more than for players: the RPG series
    registers its Aether weapons there without the Aether mod. Read with canary_unknown; remove before the canary
    world is packed. A control function names an item no mod has: its failure (PROBE_CONTROL in the log) shows that
    the probe loaded. Returns {'b/<n>' or 'i/<n>': 'block:<id>' or 'item:<id>'}."""
    import shutil
    blocks, items = canary_ids(reg)
    base = os.path.join(world_dir, 'datapacks', PROBE)
    if os.path.isdir(base):
        shutil.rmtree(base)
    fn = os.path.join(base, 'data', PROBE, 'function')
    os.makedirs(os.path.join(fn, 'b'))
    os.makedirs(os.path.join(fn, 'i'))
    json.dump({'pack': {'id': PROBE, 'min_format': 121, 'max_format': 999,
                        'description': 'Dreamcraft release check: which blocks and items the server knows'}},
              open(os.path.join(base, 'pack.mcmeta'), 'w'))
    open(os.path.join(fn, 'control.mcfunction'), 'w').write(
        f'item replace block 0 0 0 container.0 with {PROBE}:no_such_item\n')
    ids = {}
    for n, b in enumerate(blocks):
        open(os.path.join(fn, 'b', f'{n}.mcfunction'), 'w').write(f'setblock 0 0 0 {b} strict\n')
        ids[f'b/{n}'] = f'block:{b}'
    for n, it in enumerate(items):
        open(os.path.join(fn, 'i', f'{n}.mcfunction'), 'w').write(f'item replace block 0 0 0 container.0 with {it}\n')
        ids[f'i/{n}'] = f'item:{it}'
    return ids


def canary_unknown(log_text, ids):
    """The ids of the probe (canary_probe) that the server does not know: their functions failed to load."""
    return sorted({ids[f'{m.group(1)}/{m.group(2)}'] for m in PROBE_FAIL.finditer(log_text)
                   if f'{m.group(1)}/{m.group(2)}' in ids})


def canary_layout(reg, skip=frozenset()):
    """Positions of the canary: one of every block in a square at y 300, every item in chests (27 a chest, every
    second block) at y 304."""
    blocks, items = canary_ids(reg, skip)
    w = 96
    bl = [(CANARY_X + i % w, CANARY_BLOCK_Y, CANARY_Z + i // w, b) for i, b in enumerate(blocks)]
    chests = []
    for c in range((len(items) + 26) // 27):
        x, z = CANARY_X + 2 * (c % (w // 2)), CANARY_Z + 2 * (c // (w // 2))
        chests.append((x, CANARY_CHEST_Y, z, items[c * 27:(c + 1) * 27]))
    depth = max((len(bl) + w - 1) // w, 2 * ((len(chests) + w // 2 - 1) // (w // 2)))
    area = (CANARY_X, CANARY_Z, CANARY_X + w, CANARY_Z + depth)
    return bl, chests, area


def canary_datapack(world_dir, reg, version, skip=()):
    """Writes the canary data pack into a world: dc_canary:build places it, dc_canary:check (made of air and NBT tests
    only, so it loads in any later version) reports every block that became air and every item that left its chest.
    skip: ids the server does not know (canary_unknown), left out."""
    bl, chests, area = canary_layout(reg, frozenset(skip))
    base = os.path.join(world_dir, 'datapacks', 'dc_canary')
    fn = os.path.join(base, 'data', 'dc_canary', 'function')
    os.makedirs(fn, exist_ok=True)
    json.dump({'pack': {'id': 'dc_canary', 'min_format': 121, 'max_format': 999,
                        'description': f'Dreamcraft release check canary ({version})'}}, open(os.path.join(base, 'pack.mcmeta'), 'w'))
    with open(os.path.join(fn, 'build.mcfunction'), 'w') as f:
        for x, y, z, b in bl:
            f.write(f'setblock {x} {y} {z} {b} strict\n')
        for x, y, z, items in chests:
            f.write(f'setblock {x} {y} {z} minecraft:chest strict\n')
            for slot, it in enumerate(items):
                f.write(f'item replace block {x} {y} {z} container.{slot} with {it}\n')
        f.write(f'say CANARY-BUILT {len(bl)} blocks, {sum(len(c[3]) for c in chests)} items in {len(chests)} chests\n')
    with open(os.path.join(fn, 'check.mcfunction'), 'w') as f:
        for x, y, z, b in bl:
            f.write(f'execute if block {x} {y} {z} minecraft:air run say CANARY-LOST block {b}\n')
        for x, y, z, items in chests:
            for slot, it in enumerate(items):
                f.write(f'execute unless data block {x} {y} {z} Items[{{Slot:{slot}b,id:"{it}"}}] run say CANARY-LOST item {it}\n')
        f.write('say CANARY-CHECKED\n')
    x1, z1, x2, z2 = area
    manifest = {'version': version, 'blocks': len(bl), 'items': sum(len(c[3]) for c in chests), 'chests': len(chests),
                'area': area, 'probe': [x1, CANARY_BLOCK_Y, z1], 'probe2': [x2 - 1, CANARY_BLOCK_Y, z2 - 1],
                'left_out': sorted(skip)}
    json.dump(manifest, open(os.path.join(world_dir, 'dc_canary.json'), 'w'), indent=1)
    return manifest


def _region_sections(region_dir, cx, cz, cache):
    """The block sections of one chunk from an Anvil region file: {section y: (palette names, packed longs)}, or None
    when the chunk is not in the file."""
    import struct, zlib
    import nbt
    if (cx, cz) in cache:
        return cache[(cx, cz)]
    path = os.path.join(region_dir, f'r.{cx >> 5}.{cz >> 5}.mca')
    secs = None
    if os.path.exists(path):
        with open(path, 'rb') as f:
            data = f.read()
        i = 4 * ((cx & 31) + (cz & 31) * 32)
        off = int.from_bytes(data[i:i + 3], 'big') * 4096
        if off:
            n = struct.unpack('>i', data[off:off + 4])[0]
            comp, raw = data[off + 4], data[off + 5:off + 4 + n]
            raw = zlib.decompress(raw) if comp == 2 else gzip.decompress(raw) if comp == 1 else raw if comp == 3 else None
            if raw is None:
                raise ValueError(f'{path}: chunk compression {comp} is not supported')
            f = io.BytesIO(raw)
            if f.read(1)[0] != nbt.COMPOUND:
                raise ValueError(f'{path}: chunk is not a compound')
            nbt._read(f, nbt.STRING)
            secs = {}
            for s in nbt._read(f, nbt.COMPOUND).get('sections', []):
                bs = s.get('block_states')
                if bs is not None:
                    # 26.x writes a palette entry without properties as a bare name (in a list of mixed types: {'': name})
                    pal = [p if isinstance(p, str) else p.get('') or p.get('id') or p.get('Name') for p in bs['palette']]
                    secs[s['Y'].value] = (pal, bs['data'].value if 'data' in bs else None)
    cache[(cx, cz)] = secs
    return secs


def saved_block(region_dir, x, y, z, cache):
    """The block id at x y z in a saved world (region files), None when its chunk was never saved."""
    import math
    secs = _region_sections(region_dir, x >> 4, z >> 4, cache)
    if secs is None:
        return None
    pal, longs = secs.get(y >> 4, (['minecraft:air'], None))
    if len(pal) == 1 or not longs:
        return pal[0]
    bits = max(4, math.ceil(math.log2(len(pal))))
    per = 64 // bits
    idx = ((y & 15) << 8) | ((z & 15) << 4) | (x & 15)
    return pal[(longs[idx // per] >> ((idx % per) * bits)) & ((1 << bits) - 1)]


def canary_saved_air(world_dir):
    """The canary blocks that were already air when the canary world was saved: plants without soil, falling blocks,
    leaves, lanterns and half beds break while the server that built the canary keeps running (V1.6.11: 255 of 15050).
    Read from the world's region files and its build function, so start 3 checks only the blocks that the last release
    itself kept. Returns {block id}, or None when the region files cannot be read."""
    build = os.path.join(world_dir, 'datapacks', 'dc_canary', 'data', 'dc_canary', 'function', 'build.mcfunction')
    region = next((d for d in (os.path.join(world_dir, 'dimensions', 'minecraft', 'overworld', 'region'),
                               os.path.join(world_dir, 'region')) if os.path.isdir(d)), None)
    if not (region and os.path.exists(build)):
        return None
    cache, air = {}, set()
    try:
        for line in read_text(build).splitlines():
            m = re.match(r'setblock (-?\d+) (-?\d+) (-?\d+) (\S+) strict$', line)
            if m and m.group(4) != 'minecraft:chest':
                x, y, z = int(m.group(1)), int(m.group(2)), int(m.group(3))
                if saved_block(region, x, y, z, cache) in (None, 'minecraft:air'):
                    air.add(m.group(4))
    except (OSError, ValueError, KeyError, IndexError, EOFError) as e:
        print(f'canary_saved_air: {e}', file=sys.stderr)
        return None
    return air


def forceload_commands(area):
    """forceload takes at most 256 chunks per command: one command per strip of chunks."""
    x1, z1, x2, z2 = area
    cmds = []
    cz = z1 // 16
    while cz * 16 < z2:
        rows = max(1, 256 // ((x2 - x1) // 16 + 2))
        cmds.append(f'forceload add {x1} {cz * 16} {x2} {min(z2, (cz + rows) * 16 - 1)}')
        cz += rows
    return cmds


def plant_quest_progress(world_dir, user, uuid, done):
    """Marks quests done (and their tasks and rewards) for the test player's team in a stopped world, the way Quest
    Icons stores it: data/questsicons/quest_progress.dat in the overworld. done: {quest id: [task ids, reward ids]}."""
    import nbt
    import glob
    hits = glob.glob(os.path.join(world_dir, '**', 'data', 'questsicons', 'quest_progress.dat'), recursive=True)
    path = hits[0] if hits else os.path.join(world_dir, 'dimensions', 'minecraft', 'overworld', 'data', 'questsicons',
                                             'quest_progress.dat')
    level = nbt.load(os.path.join(world_dir, 'level.dat'))[1]
    dv = level.get('Data', {}).get('DataVersion', nbt.Tag(nbt.INT, 5023))
    root = nbt.load(path)[1] if os.path.exists(path) else {'DataVersion': dv, 'data': {'teams': nbt.Lst(nbt.COMPOUND)}}
    teams = root['data'].setdefault('teams', nbt.Lst(nbt.COMPOUND))
    team = next((t for t in teams if t.get('id') == uuid), None)
    if team is None:
        team = {'id': uuid, 'name': user, 'owner': uuid, 'members': nbt.Lst(nbt.COMPOUND, [{'uuid': uuid, 'name': user}]),
                'invites': nbt.Lst(nbt.STRING), 'progress': {}, 'completed': {}, 'claimed': {},
                'team_claimed': nbt.Lst(nbt.STRING), 'got_book': nbt.Lst(nbt.STRING, [uuid])}
        teams.append(team)
    when = nbt.Tag(nbt.LONG, 1765900800000)
    claimed = team.setdefault('claimed', {}).setdefault(uuid, nbt.Lst(nbt.STRING))
    for qid, (task_ids, reward_ids) in done.items():
        team['completed'][qid] = when
        for t in task_ids:
            team['progress'][t] = nbt.Tag(nbt.LONG, 1)
        for r in reward_ids:
            if r not in claimed:
                claimed.append(r)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    nbt.save(path, root)
    return path


TICKETS = 'chunk_tickets.dat'   # the forced chunks of a world, one file per dimension


def forget_forced_chunks(world_dir):
    """Takes the forced chunks out of a stopped world. The canary's area must not load before the ticks are frozen:
    in the seconds between the server's "Done" and the freeze, plants and leaves without support broke and were
    reported as blocks lost by the update (V1.8.0 check, 22.12.2026). Returns how many files were removed."""
    n = 0
    for dp, _, fns in os.walk(world_dir):
        if TICKETS in fns:
            os.remove(os.path.join(dp, TICKETS))
            n += 1
    return n


def pack_world(world_dir, out_tgz, keep_regions):
    """A small copy of a stopped world: everything but the region, entity and poi files outside the canary, and
    without its forced chunks (see forget_forced_chunks)."""
    import tarfile
    base = os.path.basename(world_dir.rstrip('/'))
    with tarfile.open(out_tgz, 'w:gz') as t:
        for dp, dns, fns in os.walk(world_dir):
            rel = os.path.relpath(dp, world_dir)
            for fn in fns:
                if fn in ('session.lock', TICKETS):
                    continue
                if fn.endswith('.mca') and fn not in keep_regions:
                    continue
                t.add(os.path.join(dp, fn), arcname=os.path.join(base, rel, fn) if rel != '.' else os.path.join(base, fn))
    return os.path.getsize(out_tgz)


def region_files(area):
    x1, z1, x2, z2 = area
    return {f'r.{rx}.{rz}.mca' for rx in range(x1 // 512, (x2 - 1) // 512 + 1) for rz in range(z1 // 512, (z2 - 1) // 512 + 1)}


# ---------------------------------------------------------------------------------------------------- CLI
def main(argv):
    if len(argv) >= 4 and argv[0] == 'facts':
        mj = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'pack', 'mods.json')
        f = facts(argv[1], argv[2], mj)
        json.dump(f, open(argv[3], 'w'), indent=1)
        print(f"{f['version']}: {len(f['client']['files'])} client mods, {len(f['server']['mods'])} server mods, "
              f"{f['quests']['count']}")
    elif len(argv) >= 3 and argv[0] == 'compare':
        prev, new = read_json(argv[1]), read_json(argv[2])
        allow = load_allow(argv[3]) if len(argv) > 3 else load_allow()
        checks, info = static_checks(new, prev, allow)
        for c in checks:
            print(('PASS ' if c['ok'] else 'FAIL ') + c['check'] + ' - ' + c['details'][:300])
        for i in info:
            print('INFO ' + i[:400])
        return 1 if any(not c['ok'] for c in checks) else 0
    else:
        print(__doc__)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
