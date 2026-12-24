"""weekly_upload.py PLAN.json STATE.json [--dry-run | --built] : the weekly CurseForge round in one go.

1. Upload every mod of the plan (skips those STATE already has).
2. Wait until CurseForge approved them (file list status 4).
3. Build each pack from its previous version with tools/repack.py (previous zips are downloaded from CurseForge),
   with the new mod files in the manifest and the new jars in the server pack (plus the pack's optional overlay).
   Stop when a file or a setting of the previous version is missing (lost_settings.py), unless the plan allows it.
4. Check that every manifest file downloads (HTTP 307), retrying while CurseForge still caches a 404.
5. Upload each pack, then its server pack as additional file (parentFileID), and wait for the approval.

The CurseForge token is never read here: the session's network proxy adds the X-Api-Token header for
minecraft.curseforge.com. STATE.json keeps the file ids, so a second run continues where the first one stopped.
Plan format: see tools/weekly/README.md.
--dry-run uploads nothing: the packs are built and their manifests checked, then it stops (a check of the plan
before the real run, and the zips the release check tests). Mods that STATE already has keep their real file ids, so
with the mods uploaded first the dry-run zips are the ones that go out; the others keep the file ids the previous packs
have as stand-ins.
--built uploads the zips of the last dry run as they are, byte for byte, instead of building them again. So exactly the
files go out that the release check has tested. It stops when they have changed since then or do not fit the plan.
"""
import hashlib, json, os, re, subprocess, sys, time, urllib.error, urllib.request, uuid, zipfile

from lost_settings import lost

UA = {'User-Agent': 'Kasax007-release/1.0'}
HERE = os.path.dirname(os.path.abspath(__file__))
REPACK = os.path.join(os.path.dirname(HERE), 'repack.py')
LIMIT = int(499.5 * 2**20)   # CurseForge's upload API took 500.0 MiB and refused 505.4 MiB (measured 18.12.2026)


def log(*a):
    print(time.strftime('%H:%M:%S'), *a, flush=True)


def sha256(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        while part := f.read(1 << 20):
            h.update(part)
    return h.hexdigest()


def fits_plan(client_zip, server_zip, pack, state, work):
    """--built: why the zips in the work folder may not go out, or None."""
    if not (os.path.exists(client_zip) and os.path.exists(server_zip)):
        return 'there is no built zip'
    man = json.loads(zipfile.ZipFile(client_zip).read('manifest.json'))
    have = {str(f['projectID']): f['fileID'] for f in man['files']}
    want = {str(pid): state['mods'][name] for pid, name in pack['files'].items()}
    want |= {str(pid): int(fid) for pid, fid in pack.get('extra_files', {}).items()}
    wrong = {pid: have.get(pid) for pid, fid in want.items() if have.get(pid) != int(fid)}
    if wrong:
        return f'other file ids in the manifest: {wrong}'
    if not man['version'].endswith(pack['version']):
        return f'it is version {man["version"]}'
    path = os.path.join(work, 'built.json')
    tested = json.load(open(path)) if os.path.exists(path) else {}
    for z in (client_zip, server_zip):
        if tested.get(os.path.basename(z)) != sha256(z):
            return f'{os.path.basename(z)} has changed since the dry run'
    return None


def upload(project, path, changelog_text, display, versions=None, relations=None, parent=None):
    meta = {'changelog': changelog_text, 'changelogType': 'markdown', 'displayName': display, 'releaseType': 'release'}
    if parent:
        meta['parentFileID'] = parent
    else:
        meta['gameVersions'] = versions
    if relations:
        meta['relations'] = {'projects': relations}
    b = uuid.uuid4().hex
    ctype = 'application/java-archive' if path.endswith('.jar') else 'application/zip'
    body = (f'--{b}\r\nContent-Disposition: form-data; name="metadata"\r\n\r\n{json.dumps(meta)}\r\n'
            f'--{b}\r\nContent-Disposition: form-data; name="file"; filename="{os.path.basename(path)}"\r\n'
            f'Content-Type: {ctype}\r\n\r\n').encode() + open(path, 'rb').read() + f'\r\n--{b}--\r\n'.encode()
    req = urllib.request.Request(f'https://minecraft.curseforge.com/api/projects/{project}/upload-file', data=body, method='POST',
                                 headers={'Content-Type': f'multipart/form-data; boundary={b}', **UA})
    try:
        with urllib.request.urlopen(req, timeout=1800) as r:
            return json.loads(r.read().decode())['id'], None
    except urllib.error.HTTPError as e:
        return None, f'HTTP {e.code} {e.read().decode()[:300]}'


def get_json(url):
    for attempt in range(4):
        try:
            return json.load(urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60))
        except Exception as e:
            if attempt == 3:
                raise
            time.sleep(10)


def status(project, file_id):
    d = get_json(f'https://www.curseforge.com/api/v1/mods/{project}/files?pageIndex=0&pageSize=10&sort=dateCreated&sortDescending=true')
    return next((f.get('status') for f in d.get('data', []) if f['id'] == file_id), None)


def additional_status(project, parent, file_id):
    d = get_json(f'https://www.curseforge.com/api/v1/mods/{project}/files/{parent}/additional-files')
    return next((f.get('status') for f in d.get('data', []) if f['id'] == file_id), None)


def additional_named(project, parent, display):
    """Id of an additional file of PARENT with this display name (pending files are listed too), else None."""
    d = get_json(f'https://www.curseforge.com/api/v1/mods/{project}/files/{parent}/additional-files')
    return next((f['id'] for f in d.get('data', []) if f.get('displayName') == display), None)


def wait_approved(check, what, minutes=120):
    t0 = time.time()
    while time.time() - t0 < minutes * 60:
        s = check()
        if s == 4:
            log(what, 'approved')
            return True
        if s in (2, 5, 6):  # changes required, rejected, ...
            log(what, 'NOT APPROVED, status', s)
            return False
        time.sleep(60)
    log(what, f'not approved after {minutes} min')
    return False


def download_code(project, file_id):
    class NoRedir(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *a, **k):
            return None
    try:
        return urllib.request.build_opener(NoRedir).open(urllib.request.Request(
            f'https://www.curseforge.com/api/v1/mods/{project}/files/{file_id}/download', headers=UA), timeout=30).status
    except urllib.error.HTTPError as e:
        return e.code
    except Exception as e:
        return str(e)[:40]


def download(project, file_id, dst):
    if os.path.exists(dst) and os.path.getsize(dst) > 0:
        return dst
    subprocess.run(['curl', '-sSL', '-A', UA['User-Agent'], '-o', dst + '.part',
                    f'https://www.curseforge.com/api/v1/mods/{project}/files/{file_id}/download'], check=True)
    os.replace(dst + '.part', dst)
    return dst


def main():
    plan = json.load(open(sys.argv[1]))
    state_path = sys.argv[2]
    dry = '--dry-run' in sys.argv[3:]
    built = '--built' in sys.argv[3:] and not dry
    state = json.load(open(state_path)) if os.path.exists(state_path) and not dry else {}
    save = lambda: json.dump(state, open(state_path, 'w'), indent=1)
    work = plan['work_dir']
    os.makedirs(work, exist_ok=True)

    # Whoever runs a server has to find out how to update it: no server pack without these steps (rule of 23.12.2026)
    for p in plan['packs']:
        text = open(p['changelog'], encoding='utf-8').read() + '\n' + (p.get('server_changelog_text') or '')
        if not re.search(r'^#+ .*update your server', text, re.I | re.M):
            sys.exit(f'{p["name"]}: the changelog has no section "How to update your server"')

    if dry:
        # mods already uploaded keep their real file ids; for the others the file ids the previous packs point to
        # stand in for the new uploads
        uploaded = json.load(open(state_path)).get('mods', {}) if os.path.exists(state_path) else {}
        for p in plan['packs']:
            prev_c = download(p['project'], p['prev_client'], os.path.join(work, f'{p["project"]}-{p["prev_client"]}.zip'))
            man = {f['projectID']: f['fileID'] for f in json.loads(zipfile.ZipFile(prev_c).read('manifest.json'))['files']}
            for pid, mod_name in p['files'].items():
                state.setdefault('mods', {})[mod_name] = uploaded.get(mod_name, man[int(pid)])
        log('dry run, real file ids:', {k: v for k, v in uploaded.items() if k in state.get('mods', {})})
        for m in plan['mods']:
            if not os.path.exists(m['jar']):
                sys.exit(f'missing jar {m["jar"]}')
        log('dry run, file ids in the packs:', state.get('mods', {}))
    # 1. mods
    for m in plan['mods']:
        if m['name'] in state.get('mods', {}):
            log(m['name'], 'already uploaded:', state['mods'][m['name']])
            continue
        if not os.path.exists(m['jar']):
            sys.exit(f'missing jar {m["jar"]}')
        if dry:   # a mod that is in no pack of the plan: never upload in a dry run
            log(m['name'], 'dry run: would upload', m['jar'])
            continue
        fid, err = upload(m['project'], m['jar'], open(m['changelog'], encoding='utf-8').read(), m['display'],
                          plan['versions'], plan.get('relations'))
        if not fid:
            sys.exit(f'{m["name"]}: upload failed: {err}')
        state.setdefault('mods', {})[m['name']] = fid
        save()
        log(m['name'], 'uploaded', fid)
    # 2. approvals
    for m in plan['mods'] if not dry else []:
        fid = state['mods'][m['name']]
        if not wait_approved(lambda: status(m['project'], fid), f'{m["name"]} {fid}'):
            sys.exit(1)

    # 3.-5. packs
    for p in plan['packs']:
        ps = state.setdefault('packs', {}).setdefault(p['name'], {})
        if ps.get('server'):
            log(p['name'], 'already uploaded:', ps)
            continue
        prev_c = download(p['project'], p['prev_client'], os.path.join(work, f'{p["project"]}-{p["prev_client"]}.zip'))
        prev_s = download(p['project'], p['prev_server'], os.path.join(work, f'{p["project"]}-{p["prev_server"]}.zip'))
        args = [sys.executable, REPACK, prev_c, prev_s, p['version'], work]
        for pid, mod_name in p['files'].items():
            args += ['--file', pid, str(state['mods'][mod_name])]
        for mod_name in p.get('server_jars', []):
            args += ['--jar', next(m['jar'] for m in plan['mods'] if m['name'] == mod_name)]
        for pid, fid in p.get('extra_files', {}).items():   # mods of other authors: project id -> CurseForge file id
            args += ['--file', pid, str(fid)]
        for jar in p.get('extra_server_jars', []):   # their jars (the same files) for the server pack
            args += ['--jar', jar]
        if p.get('overlay'):   # changed pack files (quests, configs, wover-packs), laid out like pack/overrides
            args += ['--overlay', p['overlay']]
        if p.get('readme_add'):   # a paragraph for the server pack's README.txt (repack.py --readme-add)
            args += ['--readme-add', p['readme_add']]
        for mid in p.get('server_nojar', {}):   # mod id -> reason: leaves the server pack, stays in the client pack
            args += ['--nojar', mid]
        for old, new in p.get('readme_sub', []):   # wording of the server pack's README.txt
            args += ['--readme-sub', old, new]
        if p.get('client_name'):
            args += ['--client-name', p['client_name']]
        if p.get('server_name'):
            args += ['--server-name', p['server_name']]
        name = json.loads(zipfile.ZipFile(prev_c).read('manifest.json'))['name']
        client_zip = os.path.join(work, p.get('client_name') or f'{name} {p["version"]}.zip')
        server_zip = os.path.join(work, p.get('server_name') or f'{name} {p["version"]} Server Pack.zip')
        if built:
            why = fits_plan(client_zip, server_zip, p, state, work)
            if why:
                sys.exit(f'{p["name"]}: --built, but {why}')
            log(p['name'], 'the zips of the dry run go out as they are')
        else:
            out = subprocess.run(args, capture_output=True, text=True)
            log(out.stdout.strip(), out.stderr.strip()[-500:])
            if out.returncode != 0:
                sys.exit(f'{p["name"]}: repack failed')
        # nothing the last version had may go missing by accident (rule of 24.12.2026)
        gone = [g for g in lost(prev_c, client_zip) + lost(prev_s, server_zip) if g not in p.get('lost_ok', [])]
        if gone:
            sys.exit(f'{p["name"]}: the last version had these files or settings, this one has not: {sorted(set(gone))}. '
                     'Bring them back, or name them in "lost_ok" of the plan when they have to go')
        log(p['name'], 'no file and no setting of the last version is missing')
        # before anything is uploaded: CurseForge's API resets the connection for files above 500 MiB
        if LIMIT < os.path.getsize(server_zip) < LIMIT * 1.004:   # a little too big: pack the same files again, more tightly (some minutes)
            sys.path.insert(0, os.path.dirname(REPACK))
            from zipsqueeze import squeeze
            log(p['name'], f'server pack {os.path.getsize(server_zip) / 2**20:.2f} MiB, packing it again')
            os.replace(server_zip, server_zip + '.big')
            squeeze(server_zip + '.big', server_zip)
            os.remove(server_zip + '.big')
            log(p['name'], f'server pack {os.path.getsize(server_zip) / 2**20:.2f} MiB now')
        for z in (client_zip, server_zip):
            if os.path.getsize(z) > LIMIT:
                sys.exit(f'{p["name"]}: {os.path.basename(z)} has {os.path.getsize(z) / 2**20:.1f} MiB, CurseForge takes '
                         f'{LIMIT / 2**20:.1f} MiB at most: leave out mods the server does not need (server_nojar)')
        files = json.loads(zipfile.ZipFile(client_zip).read('manifest.json'))['files']
        for attempt in range(16):
            bad = [(f['projectID'], f['fileID'], c) for f in files if (c := download_code(f['projectID'], f['fileID'])) != 307]
            if not bad:
                break
            log(p['name'], 'manifest files not downloadable yet:', bad)
            time.sleep(120)
        if bad:
            sys.exit(f'{p["name"]}: manifest files do not download: {bad}')
        log(p['name'], f'all {len(files)} manifest files download')
        changelog = open(p['changelog'], encoding='utf-8').read()
        if dry:
            sums = os.path.join(work, 'built.json')
            known = json.load(open(sums)) if os.path.exists(sums) else {}
            json.dump(known | {os.path.basename(z): sha256(z) for z in (client_zip, server_zip)}, open(sums, 'w'), indent=1)
            log(p['name'], 'dry run: would upload', client_zip, 'and', server_zip, 'with', p['display'], '/', p['server_display'])
            continue
        if not ps.get('client'):
            fid, err = upload(p['project'], client_zip, changelog, p['display'], plan['pack_versions'])
            if not fid:
                sys.exit(f'{p["name"]}: client upload failed: {err}')
            ps['client'] = fid
            save()
            log(p['name'], 'client uploaded', fid)
        server_changelog = p.get('server_changelog_text') or changelog
        for attempt in range(5):
            # a connection reset in the middle of the big upload raises instead of returning an error: count it as a
            # failed attempt, and before the next one check that CurseForge did not create the file after all
            fid = additional_named(p['project'], ps['client'], p['server_display'])
            if fid:
                log(p['name'], 'server pack is already on CurseForge:', fid)
                break
            try:
                fid, err = upload(p['project'], server_zip, server_changelog, p['server_display'], parent=ps['client'])
            except (urllib.error.URLError, OSError) as e:
                fid, err = None, repr(e)
            if fid:
                break
            log(p['name'], 'server upload failed, retrying in a minute:', err)
            time.sleep(60)
        if not fid:
            sys.exit(f'{p["name"]}: server upload failed: {err}')
        ps['server'] = fid
        save()
        log(p['name'], 'server pack uploaded', fid)
    for p in plan['packs'] if not dry else []:
        ps = state['packs'][p['name']]
        wait_approved(lambda: status(p['project'], ps['client']), f'{p["name"]} {ps["client"]}')
        wait_approved(lambda: additional_status(p['project'], ps['client'], ps['server']), f'{p["name"]} server pack {ps["server"]}')
    log('DONE', json.dumps(state))


if __name__ == '__main__':
    main()
