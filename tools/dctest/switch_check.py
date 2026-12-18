"""switch_check.py SERVER_DIR on|off : Quest Icons pack fixes, switch test. Writes pack_fixes (all on or all off) into
config/questsicons/pack_options.json, starts a fresh world and checks each fix:
- log: which fixes Quest Icons reports switched on and which mixins it applied ("Pack fix X is active");
- axolotl_legacy_variant: summoned axolotls with the old "Variant" number keep wild/gold/cyan/blue (off: lucy);
- farming_market_displays: the Market keeps its offers (log line at recipe load);
- betterend_tree_fur: End chunks with BetterEnd trees generate; the mixin shows up as active once BetterEnd's tree code loads.
Decocraft (decocraft_sink_loop) is tested with deco_test.py afterwards (crash with the switch off, none with it on)."""
import functools, json, os, re, subprocess, sys, time
print = functools.partial(print, flush=True)
sys.path.insert(0, '/tmp/claude-0/s/227496826151/scratchpad/maj/tools')
from con import Con
SP = '/tmp/claude-0/s/227496826151/scratchpad'
D, mode = sys.argv[1], sys.argv[2]
CTL = f'{SP}/maj/tools/srvctl.sh'
FIXES = ['axolotl_legacy_variant', 'decocraft_sink_loop', 'betterend_tree_fur', 'farming_market_displays']
COLOURS = {1: 'wild', 2: 'gold', 3: 'cyan', 4: 'blue'}


def sh(*a):
    with open(f'{D}/srvctl.out', 'w') as f:
        subprocess.run(['sh', CTL, D] + list(a), stdout=f, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL,
                       start_new_session=True)
    return open(f'{D}/srvctl.out').read().strip()


po = f'{D}/config/questsicons/pack_options.json'
opts = json.load(open(po))
opts['pack_fixes'] = {k: mode == 'on' for k in FIXES}
json.dump(opts, open(po, 'w'), indent=2)
props = open(f'{D}/server.properties').read()
open(f'{D}/server.properties', 'w').write(re.sub(r'(?m)^level-name=.*$', f'level-name=switch_{mode}', props))
results = []
def check(name, ok, details=''):
    results.append(ok)
    print(('PASS' if ok else 'FAIL'), name, '|', details)

print(sh('stop'), '| start:', sh('start'), '|', sh('wait', 'Done (', '300'))
c = Con(D)
# axolotls
c.send('forceload add 0 0', until='(?i)force', timeout=60)
for _ in range(30):
    if any('loaded ok' in l for l in c.send('execute if loaded 0 200 0 run say loaded ok', wait=2)):
        break
got = {}
for v, name in COLOURS.items():
    c.send(f'summon minecraft:axolotl {v * 2} 200 0 {{Variant:{v},NoAI:1b,NoGravity:1b,PersistenceRequired:1b,Tags:["sw_axo","sw_axo{v}"]}}',
           until='Summoned|Unable|Invalid|Unknown', timeout=30)
    r = c.send(f'data get entity @e[type=minecraft:axolotl,tag=sw_axo{v},limit=1] variant', until='entity data|No entity', timeout=30)
    m = next((re.search(r'entity data: "([^"]+)"', l) for l in r if 'entity data' in l), None)
    got[name] = m.group(1) if m else None
c.send('kill @e[type=minecraft:axolotl,tag=sw_axo]', until='Killed|No entity', timeout=30)
right = all(got[n] == f'minecraft:{n}' for n in COLOURS.values())
lucy = all(got[n] == 'minecraft:lucy' for n in COLOURS.values())
check('axolotl_legacy_variant ' + ('keeps the colours' if mode == 'on' else 'off: old axolotls load as lucy (the bug)'),
      right if mode == 'on' else lucy, ', '.join(f'{k} -> {v}' for k, v in got.items()))
# End generation with BetterEnd trees (Lantern Woods etc. lie in the outer islands)
c.send('execute in minecraft:the_end run forceload add 1500 1500 1600 1600', until='(?i)force|Too many', timeout=120)
t0 = time.time()
while time.time() - t0 < 240:
    r = c.send('execute in minecraft:the_end if loaded 1600 64 1600 run say end ok', wait=3)
    if any('end ok' in l for l in r):
        break
check('End chunks with BetterEnd generate', time.time() - t0 < 240, f'{time.time() - t0:.0f} s')
c.send('execute in minecraft:the_end run forceload remove all', until='(?i)force', timeout=60)
c.send('forceload remove all', until='(?i)force', timeout=60)
print('stop:', sh('stop'))
out = open(f'{D}/server.out', errors='replace').read()
active = sorted(set(re.findall(r'Pack fix (\w+) is active', out)))
switched = re.search(r'Pack fixes switched on in [^:]+: (.*)', out)
market = re.search(r'Pack fix farming_market_displays: kept (\d+) Market offers', out)
if mode == 'on':
    check('Quest Icons reports all four switched on', bool(switched) and all(f in switched.group(1) for f in FIXES)
          and 'does nothing' not in switched.group(1), switched.group(1) if switched else 'no line')
    check('mixins applied: axolotl, decocraft, market (+ betterend once its tree code loads)',
          {'axolotl_legacy_variant', 'decocraft_sink_loop', 'farming_market_displays'} <= set(active), ', '.join(active))
    check('farming_market_displays keeps the Market offers', bool(market), market.group(0) if market else 'no line')
    print('INFO betterend_tree_fur active:', 'betterend_tree_fur' in active,
          '| fur skips logged:', len(re.findall(r'Pack fix betterend_tree_fur: a BetterEnd tree', out)))
else:
    check('Quest Icons applies no pack fix', not switched and not active, f'switched line: {bool(switched)}, active: {active}')
    check('farming_market_displays off: no Market rebuild', not market, '')
print('errors:', len(re.findall(r'(?m)^\[[0-9:]+\] \[[^\]]*ERROR\]', out)),
      '| mixin warnings for questsicons:', len(re.findall(r'(?i)questsicons.packfixes.*(warn|error|fail)|(warn|error|fail).*questsicons.packfixes', out)))
for l in out.splitlines():
    if 'packfix' in l.lower() or 'Pack fix' in l:
        print('  ', l[:230])
open(f'{D}/server.properties', 'w').write(props)
print(f'RESULT {mode}: {sum(results)}/{len(results)} PASS')
