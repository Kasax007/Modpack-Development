"""repack.py OLD_CLIENT.zip OLD_SERVER.zip NEW_VERSION OUT_DIR [options]

Builds the next Dreamcraft version from the zips of the previous one, without the build cache that tools/mkpack.py
needs ($SP/packdb.json, $SP/jars, $SP/ownjars). For weekly updates that only swap a few mods or configs.

  --file PID FID      the manifest points project PID to CurseForge file FID (replaced, or added if it is new)
  --drop PID          the project leaves the manifest
  --jar PATH          this jar goes into the server pack; jars there with the same mod id (fabric.mod.json) go out
  --nojar MODID       jars with this mod id leave the server pack
  --overlay DIR       files under DIR (laid out like pack/overrides) replace or join the client overrides; the ones
                      under config/ and wover-packs/ also go into the server pack
  --modlist FILE      the client zip gets this modlist.html (else the old one stays)
  --client-name NAME / --server-name NAME   file names of the two zips (defaults below)
  --readme-add FILE   a paragraph for the server pack's README.txt (put before its BisectHosting line)
  --readme-sub A B    text A in the server pack's README.txt becomes B (stops if A is not there exactly once)

Writes OUT_DIR/Dreamcraft 26.3 NEW_VERSION.zip and OUT_DIR/Dreamcraft 26.3 NEW_VERSION Server Pack.zip. The old
version string is replaced in the server pack's root folder and in its README.txt, start.sh and start.bat; the
README's "all N mods" gets the new number of jars.
"""
import argparse, io, json, os, re, sys, zipfile


def mod_id(data):
    try:
        z = zipfile.ZipFile(io.BytesIO(data))
        return json.loads(z.read('fabric.mod.json').decode('utf-8', 'replace'), strict=False).get('id')
    except Exception:
        return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('client'); ap.add_argument('server'); ap.add_argument('version'); ap.add_argument('out')
    ap.add_argument('--file', nargs=2, type=int, action='append', default=[], metavar=('PID', 'FID'))
    ap.add_argument('--drop', type=int, action='append', default=[])
    ap.add_argument('--jar', action='append', default=[])
    ap.add_argument('--nojar', action='append', default=[])
    ap.add_argument('--overlay')
    ap.add_argument('--modlist')
    ap.add_argument('--client-name'); ap.add_argument('--server-name')
    ap.add_argument('--readme-add', help='text file: a paragraph for the server README (before the hosting line)')
    ap.add_argument('--readme-sub', nargs=2, action='append', default=[], metavar=('A', 'B'))
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)

    overlay = {}
    if a.overlay:
        for root, _, files in os.walk(a.overlay):
            for f in files:
                p = os.path.join(root, f)
                overlay[os.path.relpath(p, a.overlay).replace(os.sep, '/')] = open(p, 'rb').read()

    # client
    cz = zipfile.ZipFile(a.client)
    # Better Compatibility Checker (since 1.7) compares this version between a client and the server it pings, so it
    # is always the version of the release being built, in the client and in the server pack.
    bcc = 'config/bcc-common.json'
    src = overlay.get(bcc) or (cz.read('overrides/' + bcc) if 'overrides/' + bcc in cz.namelist() else None)
    if src is not None:
        d = json.loads(src)
        d['modpackVersion']['value'] = a.version
        overlay[bcc] = (json.dumps(d, indent=2) + '\n').encode()
    man = json.loads(cz.read('manifest.json'))
    old_version = man['version']
    files = {f['projectID']: f for f in man['files']}
    for pid in a.drop:
        files.pop(pid, None)
    for pid, fid in a.file:
        files[pid] = dict(files.get(pid, {'projectID': pid, 'required': True, 'isLocked': False}), fileID=fid)
    man['files'] = list(files.values())
    man['version'] = a.version
    name = man['name']
    client_out = os.path.join(a.out, a.client_name or f'{name} {a.version}.zip')
    with zipfile.ZipFile(client_out, 'w', zipfile.ZIP_DEFLATED) as z:
        z.writestr('manifest.json', json.dumps(man, indent=2))
        z.writestr('modlist.html', open(a.modlist, 'rb').read() if a.modlist else cz.read('modlist.html'))
        for n in cz.namelist():
            if n in ('manifest.json', 'modlist.html') or n.endswith('/'):
                continue
            rel = n[len('overrides/'):] if n.startswith('overrides/') else None
            if rel is not None and rel in overlay:
                continue
            z.writestr(n, cz.read(n))
        for rel, data in sorted(overlay.items()):
            z.writestr('overrides/' + rel, data)
    print(f'client {client_out}: {len(man["files"])} CurseForge files, {old_version} -> {a.version}')

    # server
    sz = zipfile.ZipFile(a.server)
    jars = {}
    for p in a.jar:
        data = open(p, 'rb').read()
        jars[os.path.basename(p)] = (mod_id(data), data)
    out_ids = {mid for mid, _ in jars.values()} | set(a.nojar)
    old_root = sz.namelist()[0].split('/')[0]
    new_root = old_root.replace(old_version, a.version)
    server_out = os.path.join(a.out, a.server_name or f'{name} {a.version} Server Pack.zip')
    removed, n_mods = [], 0
    final_jars = len(jars) + sum(1 for n in sz.namelist() if n.split('/', 1)[1].startswith('mods/') and n.endswith('.jar')
                                 and mod_id(sz.read(n)) not in out_ids)
    with zipfile.ZipFile(server_out, 'w', zipfile.ZIP_DEFLATED) as z:
        for n in sz.namelist():
            if n.endswith('/'):
                continue
            rel = n.split('/', 1)[1]
            data = sz.read(n)
            if rel.startswith('mods/') and rel.endswith('.jar'):
                if mod_id(data) in out_ids:
                    removed.append(os.path.basename(rel))
                    continue
                n_mods += 1
            if rel in overlay and rel.startswith(('config/', 'wover-packs/')):
                continue
            if rel in ('README.txt', 'start.sh', 'start.bat'):
                text = data.decode('utf-8').replace(old_version, a.version)
                if rel == 'README.txt':
                    text = re.sub(r'all \d+ mods', f'all {final_jars} mods', text)
                    for old, new in a.readme_sub:
                        if text.count(old) != 1:
                            sys.exit(f'README.txt: {old!r} is there {text.count(old)} times, not once')
                        text = text.replace(old, new)
                    if a.readme_add:
                        add = open(a.readme_add, encoding='utf-8').read().rstrip('\n') + '\n'
                        i = text.find('Need a server?')
                        text = text[:i] + add + text[i:] if i >= 0 else text.rstrip('\n') + '\n' + add
                data = text.encode('utf-8')
            z.writestr(f'{new_root}/{rel}', data)
        for fname, (_, data) in sorted(jars.items()):
            z.writestr(f'{new_root}/mods/{fname}', data)
            n_mods += 1
        for rel, data in sorted(overlay.items()):
            if rel.startswith(('config/', 'wover-packs/')):
                z.writestr(f'{new_root}/{rel}', data)
    missing = set(a.nojar) - {mod_id(sz.read(n)) for n in sz.namelist() if n.endswith('.jar')}
    if missing:
        sys.exit(f'--nojar: not in the server pack: {sorted(missing)}')
    print(f'server {server_out}: {n_mods} mods, {os.path.getsize(server_out) / 2**20:.1f} MiB, out: {removed}, in: {sorted(jars)}')


if __name__ == '__main__':
    sys.exit(main())
