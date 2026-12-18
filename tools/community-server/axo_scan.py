"""axo_scan.py REGION... : axolotls in the overworld entity region files of the community server, in the backup of
10:37 UTC (/sicherung-vor-1.7.0/world, extracted) and in the live world. Prints UUID, position, the old colour
("Variant" number, backup) and the colour now ("variant" text, live). Region names like r.1.0. Files go to $SP/maj/axo."""
import io, json, struct, sys, zlib, gzip, urllib.request, urllib.parse
SP = '/tmp/claude-0/s/227496826151/scratchpad'
sys.path.insert(0, f'{SP}/p1/wt/tools'); sys.path.insert(0, f'{SP}/p1/wt/tools/dctest')
import bisecthosting as bh
import nbt
SID = 'cea4ac7f'
NAMES = {0: 'lucy', 1: 'wild', 2: 'gold', 3: 'cyan', 4: 'blue'}


def fetch(path):
    req = urllib.request.Request(bh.BASE + f'/servers/{SID}/files/contents?file=' + urllib.parse.quote(path), method='POST',
                                 headers=bh.HEAD, data=json.dumps({'file': path}).encode())
    with urllib.request.urlopen(req, timeout=120) as r:
        return r.read()


def chunks(data):
    for idx in range(1024):
        off = int.from_bytes(data[idx * 4:idx * 4 + 3], 'big'); cnt = data[idx * 4 + 3]
        if not off or not cnt:
            continue
        p = off * 4096
        n = struct.unpack('>I', data[p:p + 4])[0]; ctype = data[p + 4]; raw = data[p + 5:p + 4 + n]
        body = zlib.decompress(raw) if ctype == 2 else gzip.decompress(raw) if ctype == 1 else raw
        f = io.BytesIO(body); f.read(1); nbt._read(f, nbt.STRING)
        yield nbt._read(f, nbt.COMPOUND)


def uuid(ints):
    v = 0
    for i in ints:
        v = (v << 32) | (i & 0xFFFFFFFF)
    h = f'{v:032x}'
    return f'{h[:8]}-{h[8:12]}-{h[12:16]}-{h[16:20]}-{h[20:]}'


def axolotls(data):
    out = {}
    for c in chunks(data):
        pos = nbt.plain(c.get('Position', [0, 0]))
        for e in c.get('Entities', []):
            if e.get('id') != 'minecraft:axolotl':
                continue
            u = uuid(nbt.plain(e['UUID']))
            v = e.get('Variant')
            out[u] = {'chunk': pos, 'pos': [round(x, 1) for x in nbt.plain(e['Pos'])],
                      'old': NAMES.get(nbt.plain(v)) if isinstance(v, nbt.Tag) else v,
                      'now': e.get('variant'), 'bucket': nbt.plain(e.get('FromBucket', nbt.Tag(1, 0))),
                      'name': 'yes' if e.get('CustomName') else ''}
    return out


if __name__ == '__main__':
    for reg in sys.argv[1:]:
        back = fetch(f'/sicherung-vor-1.7.0/world/dimensions/minecraft/overworld/entities/{reg}.mca')
        live = fetch(f'/world/dimensions/minecraft/overworld/entities/{reg}.mca')
        open(f'{SP}/maj/axo/{reg}.backup.mca', 'wb').write(back); open(f'{SP}/maj/axo/{reg}.live.mca', 'wb').write(live)
        a, b = axolotls(back), axolotls(live)
        print(f'{reg}: backup {len(back)} bytes, {len(a)} axolotls; live {len(live)} bytes, {len(b)} axolotls')
        for u in sorted(set(a) | set(b)):
            x, y = a.get(u, {}), b.get(u, {})
            print(f"  {u} chunk {x.get('chunk') or y.get('chunk')} pos {x.get('pos') or y.get('pos')} "
                  f"old={x.get('old')} live={y.get('old') or y.get('now')} bucket={x.get('bucket', y.get('bucket'))}")
