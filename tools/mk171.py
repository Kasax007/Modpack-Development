"""mk171.py OUT_DIR QI_FILE_ID QI_JAR BC_FILE_ID BC_JAR: Dreamcraft V1.7.1 from the V1.7.0 zips ($SP/maj/out) with
tools/repack.py.

V1.7.1 = V1.7.0 + Quest Icons 1.3.9 + Beach Craft 3.4.14. Quest Icons holds the fixes for other mods; the pack switches
them on in config/questsicons/pack_options.json ("pack_fixes"): axolotls saved before More Axolotl Variants keep their
colour, Decocraft sinks no longer loop on chunk load, and the BetterEnd and Farming for Blockheads Market fixes that
were part of Beach Craft before. The manifest gets the CurseForge file ids of both mods (--file), the server pack their
jars (--jar), both the repo's overrides (--overlay). The README of V1.7.0 already has the command list, so no
--readme-add. Then tools/slim_server.py (CurseForge's 500 MiB upload limit)."""
import os, subprocess, sys
SP = '/tmp/claude-0/s/227496826151/scratchpad'
W = f'{SP}/p1/wt'
OLD = f'{SP}/maj/out'
out, qi_id, qi_jar, bc_id, bc_jar = sys.argv[1:6]
os.makedirs(out, exist_ok=True)
cmd = [sys.executable, f'{W}/tools/repack.py', f'{OLD}/Dreamcraft 26.3 V1.7.0.zip', f'{OLD}/Dreamcraft 26.3 V1.7.0 Server Pack.zip',
       'V1.7.1', out, '--overlay', f'{W}/pack/overrides', '--file', '690531', qi_id, '--file', '1010922', bc_id,
       '--jar', qi_jar, '--jar', bc_jar]
rc = subprocess.call(cmd)
if rc:
    sys.exit(rc)
sys.exit(subprocess.call([sys.executable, f'{W}/tools/slim_server.py', f'{out}/Dreamcraft 26.3 V1.7.1 Server Pack.zip']))
