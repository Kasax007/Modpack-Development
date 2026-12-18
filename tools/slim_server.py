"""slim_server.py SERVER-PACK.zip : keeps the Dreamcraft server pack below CurseForge's upload limit.

CurseForge's upload API answers "413 Payload Too Large" above 500 MiB (measured 18.12.2026: 500.0 MiB accepted, 505.4
MiB refused). The V1.7.0 server pack came to 552.6 MiB. A server does not need the mods that only draw menus, animations
and effects on the client, so they leave the server pack (players keep them in the client pack), together with the
images of FancyMenu's loading screens. WorldEdit, an admin tool nobody asked for on the community server, leaves it
too. The zip is written again with the strongest deflate level, and the mod count in README.txt is corrected.
Every removed mod is listed in tools/dctest/continuity_allow.json, so the release check knows it went on purpose.
"""
import os, re, sys, zipfile, json, io

# mod id -> why the server does not need it
DROP = {
    'fancymenu': 'menus and loading screens are drawn by the client',
    'konkrete': 'library of FancyMenu',
    'melody': 'audio library of FancyMenu',
    'skinlayers3d': '3D skin layers, drawn by the client',
    'notenoughanimations': 'player animations, drawn by the client',
    'entityculling': 'skips drawing hidden entities on the client',
    'subtle_effects': 'visual effects on the client',
    'particular': 'particle effects on the client',
    'sound_physics_remastered': 'sound effects on the client',
    'mezz_config_gui': 'settings screen for JEI on the client (mezz_config itself stays: JEI needs it)',
    'biomemusic': 'music on the client',
    'durabilitytooltip': 'tooltips on the client',
    'worldedit': 'admin tool; left out to stay below the upload limit',
}
DROP_PATHS = ('config/fancymenu/',)
LIMIT = 500 * 2**20


def mod_id(data):
    try:
        m = json.loads(zipfile.ZipFile(io.BytesIO(data)).read('fabric.mod.json').decode('utf-8', 'replace'), strict=False)
        return m.get('id')
    except Exception:
        return None


def main(path):
    src = zipfile.ZipFile(path)
    tmp = path + '.slim'
    dropped, kept_mods = [], 0
    with zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as out:
        readme = None
        for i in src.infolist():
            rel = i.filename.split('/', 1)[1] if '/' in i.filename else i.filename
            data = src.read(i.filename)
            if rel.startswith('mods/') and rel.endswith('.jar'):
                mid = mod_id(data)
                if mid in DROP:
                    dropped.append(f'{mid} ({os.path.basename(rel)})')
                    continue
                kept_mods += 1
            if any(rel.startswith(p) for p in DROP_PATHS):
                continue
            if rel == 'README.txt':
                readme = (i, data)
                continue
            zi = zipfile.ZipInfo(i.filename, date_time=i.date_time)
            zi.external_attr = i.external_attr
            out.writestr(zi, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
        if readme:
            i, data = readme
            text = data.decode('utf-8')
            text = re.sub(r'all \d+ mods', f'all {kept_mods} mods', text)
            if 'Client-only mods' not in text:
                text = text.rstrip('\n') + ('\nClient-only mods (menus, loading screens, animations, visual effects) are not in the server '
                                            'pack: players have them in the client pack. WorldEdit is not in it either.\n')
            zi = zipfile.ZipInfo(i.filename, date_time=i.date_time)
            zi.external_attr = i.external_attr
            out.writestr(zi, text.encode('utf-8'), compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
    os.replace(tmp, path)
    size = os.path.getsize(path)
    print(f'server pack: {kept_mods} mods, {size / 2**20:.1f} MiB (limit 500 MiB); left out: {", ".join(dropped)}')
    if size > LIMIT - 2**20:
        sys.exit('STOP: still too big for the CurseForge upload')


if __name__ == '__main__':
    main(sys.argv[1])
