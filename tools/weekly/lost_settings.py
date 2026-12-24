"""lost_settings.py OLD.zip NEW.zip : files and settings the last version of a pack had and the new one has not.

A pack is built from its last version plus changed files. A config that was written from a shorter source than the last
version's file silently loses the rest, and nobody notices before the players do. So this compares the two zips of a
client pack (overrides/) or a server pack (its one folder, without mods/): files that are gone, and settings that are
gone from JSON, TOML and properties files. Entries of a list count by their "id". weekly_upload.py stops on every find
that the plan does not name in "lost_ok" (rule of 24.12.2026).
Exit status 1 when something is lost."""
import json, re, sys, zipfile

LINE = re.compile(r'^\s*("?[\w.\-:/ ]+"?)\s*[=:]')
HEAD = re.compile(r'^\s*\[+\s*([^\[\]]+?)\s*\]+\s*(#.*)?$')


def tree(z):
    """path inside the pack -> zip entry"""
    names = [i for i in z.infolist() if not i.is_dir()]
    root = 'overrides/' if any(i.filename.startswith('overrides/') for i in names) else names[0].filename.split('/')[0] + '/'
    out = {i.filename[len(root):]: i for i in names if i.filename.startswith(root)}
    return {k: v for k, v in out.items() if not k.startswith('mods/')}


def keys(o, path=''):
    if isinstance(o, dict):
        for k, v in o.items():
            yield f'{path}/{k}'
            yield from keys(v, f'{path}/{k}')
    elif isinstance(o, list):
        for v in o:
            if isinstance(v, dict) and isinstance(v.get('id'), (str, int)):
                yield f'{path}[{v["id"]}]'
                yield from keys(v, f'{path}[{v["id"]}]')


def settings(name, data):
    """the settings of a file as a set of paths, or None for a file of another kind"""
    text = data.decode('utf-8', 'replace')
    if name.endswith(('.json', '.json5', '.mcmeta')):
        try:
            return set(keys(json.loads(text)))
        except ValueError:   # JSON5 with comments: line by line
            return {m[1].strip('" ') for m in map(LINE.match, text.split('\n')) if m}
    if name.endswith(('.toml', '.properties', '.cfg', '.conf', '.txt')) and '=' in text:
        out, head = set(), ''
        for line in text.split('\n'):
            if line.lstrip().startswith(('#', '//')):
                continue
            if m := HEAD.match(line):
                head = m[1] + '.'
            elif m := LINE.match(line):
                out.add(head + m[1].strip('" '))
        return out
    return None


def lost(old_path, new_path):
    """['config/a.json (file)', 'config/b.json: /key', …], only the topmost key of a lost branch"""
    out = []
    with zipfile.ZipFile(old_path) as a, zipfile.ZipFile(new_path) as b:
        x, y = tree(a), tree(b)
        for name in sorted(x):
            if name not in y:
                out.append(f'{name} (file)')
                continue
            if (x[name].CRC, x[name].file_size) == (y[name].CRC, y[name].file_size):
                continue
            p, q = settings(name, a.read(x[name])), settings(name, b.read(y[name]))
            if p is None or q is None:
                continue
            gone = p - q
            out += [f'{name}: {k}' for k in sorted(gone) if not any(k != g and k.startswith((g + '/', g + '[')) for g in gone)]
    return out


if __name__ == '__main__':
    found = lost(*sys.argv[1:3])
    print('\n'.join(found) or 'nothing lost')
    sys.exit(bool(found))
