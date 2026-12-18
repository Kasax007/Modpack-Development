"""deco_test.py SERVER_DIR realistic|row : Decocraft sinks (rest_on_below) in a test world, then a restart, so the
footprint repair (DecoFootprintRepair.onChunkLoad) runs on every forced chunk. Reports a crash, a hang or a clean start.
Each arrangement gets its own chunk (x = 1000 + 32 * n, z = 1000)."""
import functools, os, re, subprocess, sys, time
print = functools.partial(print, flush=True)
sys.path.insert(0, '/tmp/claude-0/s/227496826151/scratchpad/maj/tools')
from con import Con
SP = '/tmp/claude-0/s/227496826151/scratchpad'
D, mode = sys.argv[1], sys.argv[2]
ONLY = sys.argv[3] if len(sys.argv) > 3 else None
CTL = f'{SP}/maj/tools/srvctl.sh'
SINKS = [f'decocraft:{k}_sink_{c}{o}' for k in ('kitchen',) for c in ('black', 'brass', 'gold', 'rose_gold', 'silver') for o in ('', '_on')] + \
        [f'decocraft:{k}_sink_{c}{o}' for k in ('round', 'square') for c in ('black', 'gold', 'rose_gold', 'silver') for o in ('', '_on')]
COUNTER = 'decocraft:bathroom_counter_oak'
if mode == 'realistic':
    cases = {
        'A floating sink': [(0, 200, 0, 'decocraft:kitchen_sink_silver')],
        'B two sinks side by side': [(0, 200, 0, 'decocraft:kitchen_sink_silver'), (1, 200, 0, 'decocraft:kitchen_sink_gold')],
        'C sink on a counter': [(0, 199, 0, COUNTER), (0, 200, 0, 'decocraft:kitchen_sink_silver')],
        'D sink on a sink': [(0, 199, 0, 'decocraft:kitchen_sink_silver'), (0, 200, 0, 'decocraft:kitchen_sink_gold')],
        'E round and square sink': [(0, 200, 0, 'decocraft:round_sink_silver'), (3, 200, 0, 'decocraft:square_sink_silver')],
        'F sink next to a counter': [(0, 200, 0, COUNTER), (1, 200, 0, 'decocraft:kitchen_sink_silver')],
    }
if ONLY:
    cases = {k: v for k, v in cases.items() if k.startswith(ONLY)} if mode == 'realistic' else cases
if mode != 'realistic':
    cases = {'G all 26 sinks in a row': [(i, 200, 0, s) for i, s in enumerate(SINKS)]}


def sh(*a):
    # the console holder (sleep > console.fifo) started by 'start' inherits the pipes: capture only to a file
    with open(f'{D}/srvctl.out', 'w') as f:
        subprocess.run(['sh', CTL, D] + list(a), stdout=f, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                       start_new_session=True)
    return open(f'{D}/srvctl.out').read().strip()


props = open(f'{D}/server.properties').read()
open(f'{D}/server.properties', 'w').write(re.sub(r'(?m)^level-name=.*$', f'level-name=decotest_{mode}', props))
print(sh('stop'), '| start:', sh('start'), '|', sh('wait', 'Done (', '200'))
c = Con(D)
for n, (name, blocks) in enumerate(cases.items()):
    x0, z0 = 1000 + 32 * n, 1000
    c.send(f'forceload add {x0} {z0}', until='force loaded|Marked chunk', timeout=60)
    for _ in range(30):
        if any('test passed' in l for l in c.send(f'execute if loaded {x0} 200 {z0} run say test passed', wait=2)):
            break
    for dx, y, dz, b in blocks:
        r = c.send(f'setblock {x0 + dx} {y} {z0 + dz} {b}', wait=1.5)
        print(name, b, '->', [l for l in r if 'Changed' in l or 'Unknown' in l or 'Could not' in l or 'Error' in l or 'not loaded' in l][:1])
for n, (name, blocks) in enumerate(cases.items()):
    x0 = 1000 + 32 * n
    for dx, y, dz, b in blocks:
        r = c.send(f'execute if block {x0 + dx} {y} {1000 + dz} {b} run say present {name}', wait=1.5)
        print('check', name, b, 'present' if any('present' in l for l in r) else 'MISSING')
print(c.send('save-all flush', until='Saved the game', timeout=120)[-1:])
print('stop:', sh('stop'))
print('restart:', sh('start'), '|', sh('wait', 'Done (', '240'))
out = open(f'{D}/server.out', errors='replace').read()
print('StackOverflowError' in out and 'CRASH: StackOverflowError' or 'no StackOverflowError',
      '| Encountered an unexpected exception' in out and 'CRASHED' or '| no crash',
      '| Done:', bool(re.search(r'Done \(', out)))
for l in out.splitlines():
    if 'could not work out the cells' in l or 'ERROR' in l:
        print('  ', l[:220])
print('final stop:', sh('stop'))
open(f'{D}/server.properties', 'w').write(props)
