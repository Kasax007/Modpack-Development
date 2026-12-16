#!/usr/bin/env python3
"""spawn_claim.py SERVER-ID claim|check|watch [OP]: the spawn of the community server as a server claim of Open Parties
and Claims, done from the console of Bisect Hosting (tools/bisecthosting.py).

  claim   runs  execute as OP run oclaims server claim 416 208 511 303 anyway  and then the TNT check
  check   only the TNT check
  watch   reads the console log every two minutes until OP joins, then does what "claim" does (at most 12 hours)

OP (default iwaL) must be online and an op (level 2 or more): OPAC's /oclaims needs a player, also from the console, and
it checks that this player may make server claims. The claim belongs to the server (00000000-...), not to OP; "anyway"
allows it while OP is somewhere else. Blocks 416..511 x 208..303 are the world spawn (464 110 256) and 48 blocks to
each side: chunks 26..31 x 13..18 (36 chunks).

The TNT check: a 3x3x3 stone cube at y 299..301 above the spawn (only where all 27 blocks are air: they become
structure_void first, so nothing else is touched), TNT in the middle; in the claim all 26 stone blocks must be left.
Afterwards the cube is gone again, and the chunk is force-loaded only for the check.

A data pack cannot do this: Minecraft parses functions on a worker thread, where OPAC's "server" literal does not load
("Failed to load function"), and a function has no op player. Test of exactly these commands:
tools/dctest/dcrun.sh sccon -Pscene=spawnclaim -Pconsole (SpawnClaim.java).
"""
import os, re, sys, time

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
import bisecthosting as bh  # noqa: E402

AREA = '416 208 511 303'
SPOT = (470, 262)   # inside the claim, chunk 29,16


def log(*a):
    print(time.strftime('%H:%M:%S', time.gmtime()), *a, flush=True)


def console(sid, cmd, wait=3):
    """Sends one console command; returns what the log got in the next WAIT seconds."""
    mark = len(bh.read(sid, '/logs/latest.log'))
    st, txt = bh.call('POST', f'/servers/{sid}/command', {'command': cmd})
    if st not in (200, 204):
        raise RuntimeError(f'command {cmd!r}: {st} {txt[:200]}')
    time.sleep(wait)
    new = bh.read(sid, '/logs/latest.log')[mark:]
    log('console>', cmd, '->', [line[line.find(']: ') + 3:][:160] for line in new.splitlines() if ']: ' in line][-6:])
    return new


def filled(text):
    m = re.search(r'Successfully filled (\d+) block', text)
    return int(m.group(1)) if m else -1


def blast(sid, x, z):
    """Stone left of 26 after the TNT, -1 when the place was not free (nothing built then)."""
    box = f'{x - 1} 299 {z - 1} {x + 1} 301 {z + 1}'
    was_loaded = ' is marked for force loading' in console(sid, f'forceload query {x} {z}')
    if not was_loaded:
        console(sid, f'forceload add {x} {z}', 5)
    left = -1
    if filled(console(sid, f'fill {box} minecraft:structure_void replace minecraft:air')) == 27:
        console(sid, f'fill {box} minecraft:stone replace minecraft:structure_void')
        console(sid, f'setblock {x} 300 {z} minecraft:air')
        console(sid, f'summon minecraft:tnt {x}.5 300 {z}.5 {{fuse:2}}', 6)
        left = max(0, filled(console(sid, f'fill {box} minecraft:glass replace minecraft:stone')))
        console(sid, f'fill {box} minecraft:air replace minecraft:glass')
    else:
        console(sid, f'fill {box} minecraft:air replace minecraft:structure_void')
        log('the place above the spawn is not free: no TNT check')
    if not was_loaded:
        console(sid, f'forceload remove {x} {z}')
    return left


def check(sid):
    left = blast(sid, *SPOT)
    ok = left == 26
    log(f'TNT check: {left} of 26 stone left -', 'PASS (the spawn is protected)' if ok else 'FAIL')
    return ok


def claim(sid, op):
    text = console(sid, f'execute as {op} run oclaims server claim {AREA} anyway', 15)
    if 'Unknown or incomplete command' in text or 'Incorrect argument' in text:
        sys.exit('STOP: the console did not take the command (is OPAC on the server?)')
    if 'No entity was found' in text:
        sys.exit(f'STOP: {op} is not online')
    return check(sid)


def online(sid, op):
    """True when OP's last join in the current log is not followed by a leave."""
    text = bh.read(sid, '/logs/latest.log')
    j, l = text.rfind(f' {op} joined the game'), text.rfind(f' {op} left the game')
    return j > l


def watch(sid, op):
    t0 = time.time()
    while time.time() - t0 < 12 * 3600:
        try:
            if bh.get(f'/servers/{sid}/resources')['attributes']['current_state'] == 'running' and online(sid, op):
                log(op, 'is online')
                time.sleep(20)   # let the login settle
                return claim(sid, op)
        except Exception as e:   # the panel or the log can be away for a moment
            log('watch:', e)
        time.sleep(120)
    sys.exit(f'STOP: {op} did not come online in 12 hours')


if __name__ == '__main__':
    if len(sys.argv) < 3 or sys.argv[2] not in ('claim', 'check', 'watch'):
        sys.exit(__doc__)
    sid, what = sys.argv[1], sys.argv[2]
    op = sys.argv[3] if len(sys.argv) > 3 else 'iwaL'
    ok = {'claim': lambda: claim(sid, op), 'check': lambda: check(sid), 'watch': lambda: watch(sid, op)}[what]()
    sys.exit(0 if ok else 1)
