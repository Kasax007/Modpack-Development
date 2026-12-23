"""bisecthosting.py: small client for the BisectHosting game panel (Starbase, a Pterodactyl client API).

The API key is never in this file or on the command line: the session's network proxy adds it to every request to
games.bisecthosting.com (saved once through the credential form). Without the proxy every call answers 401.

  python3 bisecthosting.py servers                  list the servers (identifier, name)
  python3 bisecthosting.py ls SID [DIR]             list a folder
  python3 bisecthosting.py cat SID PATH             print a text file
  python3 bisecthosting.py res SID                  state, RAM, CPU, disk, uptime
  python3 bisecthosting.py backups SID              the daily backups
  python3 bisecthosting.py cmd SID 'COMMAND'        send a console command (the server must be running)
  python3 bisecthosting.py log SID [N]              the last N lines of logs/latest.log (default 40)
  python3 bisecthosting.py push SID LOCAL REMOTE    copy a local folder of text files (a data pack) to REMOTE

What works and what does not (tested 16.12.2026):
  - files: create-folder {root,name}, copy {location} ("name copy.ext"), rename {root, files:[{from,to}]} (also moves),
    write?file=PATH with the JSON body {file, content} (the panel strips the last newline; a raw body writes 0 bytes),
    contents?file=PATH as POST {file} reads.
  - power {signal}, command {command}, backups (dailybackups, .../list?directory=), resources, startup,
    network/allocations, schedules?include=tasks.
  - minecraft/jars/{id}/install: ONLY with {"type": "update"} (installs on top). "install" without an instance name
    DELETES ALL FILES. Instances are limited to 15 GB.
  - files/pull {url, directory, filename, foreground: true}: the server downloads a file (a jar) itself, checked by its
    size afterwards (works since 18.12.2026; on the 16th nothing arrived).
  - Not possible from the container: uploading jars (the upload goes to the Wings host on port 8080 and the proxy only
    does 443), files/wget (403, staff only), SFTP (port 2022, no password).
Never wipe, reset or delete on the server without the user's explicit consent, and check the backups first.
"""
import http.client, json, sys, time, urllib.request, urllib.error, urllib.parse

BASE = 'https://games.bisecthosting.com/api/client'
HEAD = {'Accept': 'application/json', 'Content-Type': 'application/json',
        'Authorization': 'Bearer proxy-injected', 'User-Agent': 'Kasax007-admin/1.0'}


def call(method, path, body=None):
    """One API call; returns (status, text). body is sent as JSON. "Too many requests" (429) means that nothing was done,
    so every call waits and asks again. Reading and writing a file can be repeated without harm: they are tried up to
    three times when the connection breaks or Bisect's web server answers with an error page (22.12.2026: "Something
    went wrong" during a snapshot)."""
    repeat = method == 'GET' or '/files/contents' in path or '/files/write' in path
    tries = busy = 0
    while True:
        try:
            st, txt = _call(method, path, body)
        except (OSError, http.client.HTTPException):   # URLError, timeouts and lost connections are OSErrors
            if not repeat or tries == 2:
                raise
            st, txt = 0, ''
        if st == 429 and busy < 10:
            busy += 1
            time.sleep(min(60, 6 * busy))
        elif st == 0 or (repeat and tries < 2 and st >= 500 and '<html' in txt.lower()):
            tries += 1
            time.sleep(5 * tries)
        else:
            return st, txt


def _call(method, path, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, headers=HEAD, method=method)
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            return r.status, r.read().decode('utf-8', 'replace')
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode('utf-8', 'replace')[:600]


def get(path):
    st, txt = call('GET', path)
    if st != 200:
        raise RuntimeError(f'GET {path}: {st} {txt[:200]}')
    return json.loads(txt)


def ls(sid, d='/'):
    out = []
    for x in get(f'/servers/{sid}/files/list?directory=' + urllib.parse.quote(d)).get('data', []):
        a = x['attributes']
        out.append((a['name'], a['is_file'], a['size'], a.get('modified_at', '')[:19]))
    return out


def read(sid, path):
    st, txt = call('POST', f'/servers/{sid}/files/contents?file=' + urllib.parse.quote(path), {'file': path})
    if st != 200:
        raise RuntimeError(f'read {path}: {st} {txt[:200]}')
    return txt


def write(sid, path, content):
    """Writes a text file. The panel drops the final newline, which Minecraft and the mods do not mind."""
    st, txt = call('POST', f'/servers/{sid}/files/write?file=' + urllib.parse.quote(path), {'file': path, 'content': content})
    if st not in (200, 204):
        raise RuntimeError(f'write {path}: {st} {txt[:200]}')


def mkdir(sid, path):
    """Creates the folder PATH and its parents; folders that already exist are fine."""
    parts = [p for p in path.strip('/').split('/') if p]
    for i in range(len(parts)):
        root = '/' + '/'.join(parts[:i])
        if parts[i] in [n for n, is_file, _, _ in ls(sid, root) if not is_file]:
            continue
        st, txt = call('POST', f'/servers/{sid}/files/create-folder', {'root': root, 'name': parts[i]})
        if st not in (200, 204):
            raise RuntimeError(f'create-folder {root}/{parts[i]}: {st} {txt[:200]}')


def backups(sid):
    """The daily backups, newest first. The panel's list is not always complete (23.12.2026: between 9 and 13 of 13 in six
    calls), so the answers of four calls are put together."""
    found = {}
    for _ in range(4):
        for b in get(f'/servers/{sid}/dailybackups').get('data', []):
            a = b.get('attributes', b)
            found[a['backup']] = a
        time.sleep(1)
    return [found[k] for k in sorted(found, reverse=True)]


def push(sid, local, remote):
    """Copies the text files under the local folder to the remote folder (created as needed); returns the files."""
    import os
    done = []
    for d, dirs, files in sorted(os.walk(local)):
        dirs.sort()
        rel = os.path.relpath(d, local)
        rdir = remote.rstrip('/') + ('' if rel == '.' else '/' + rel.replace(os.sep, '/'))
        mkdir(sid, rdir)
        for f in sorted(files):
            with open(os.path.join(d, f), encoding='utf-8') as fh:
                write(sid, rdir + '/' + f, fh.read())
            done.append(rdir + '/' + f)
    return done


def main(argv):
    if not argv:
        print(__doc__)
        return
    op = argv[0]
    if op == 'servers':
        for s in get('/')['data']:
            a = s['attributes']
            print(a['identifier'], a['name'])
    elif op == 'ls':
        for name, is_file, size, mod in ls(argv[1], argv[2] if len(argv) > 2 else '/'):
            print(f"{'f' if is_file else 'd'} {size:>14,} {mod} {name}")
    elif op == 'cat':
        sys.stdout.write(read(argv[1], argv[2]))
    elif op == 'res':
        r = get(f'/servers/{argv[1]}/resources')['attributes']
        res = r['resources']
        print(r['current_state'], f"RAM {res['memory_bytes'] / 2**30:.1f} GB", f"CPU {res['cpu_absolute']:.0f}%",
              f"disk {res['disk_bytes'] / 2**30:.1f} GB", f"uptime {res['uptime'] / 3.6e6:.1f} h")
    elif op == 'backups':
        for b in backups(argv[1]):
            print(json.dumps(b)[:300])
    elif op == 'log':
        lines = read(argv[1], '/logs/latest.log').splitlines()
        print('\n'.join(lines[-int(argv[2] if len(argv) > 2 else 40):]))
    elif op == 'push':
        for f in push(argv[1], argv[2], argv[3]):
            print('written', f)
    elif op == 'cmd':
        st, txt = call('POST', f'/servers/{argv[1]}/command', {'command': argv[2]})
        print(st, txt[:200])
    else:
        print(__doc__)


if __name__ == '__main__':
    main(sys.argv[1:])
