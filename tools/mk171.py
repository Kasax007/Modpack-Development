"""mk171.py OUT_DIR: Dreamcraft V1.7.1 from the V1.7.0 zips ($SP/maj/out) with tools/repack.py.

V1.7.1 = V1.7.0 + Dreamcraft Fixes 1.1.0 (pack/overrides/mods, built from tools/dcfixes): axolotls saved before More
Axolotl Variants keep their colour. The client gets the jar through the overlay (overrides/mods), the server pack
through --jar. The README of V1.7.0 already has the command list, so no --readme-add. Then tools/slim_server.py
(CurseForge's 500 MiB upload limit)."""
import os, subprocess, sys
SP = '/tmp/claude-0/s/227496826151/scratchpad'
W = f'{SP}/p1/wt'
OLD = f'{SP}/maj/out'
out = sys.argv[1]
os.makedirs(out, exist_ok=True)
fix = f'{W}/pack/overrides/mods/dreamcraft-fixes-1.1.0.jar'
cmd = [sys.executable, f'{W}/tools/repack.py', f'{OLD}/Dreamcraft 26.3 V1.7.0.zip', f'{OLD}/Dreamcraft 26.3 V1.7.0 Server Pack.zip',
       'V1.7.1', out, '--overlay', f'{W}/pack/overrides', '--jar', fix]
rc = subprocess.call(cmd)
if rc:
    sys.exit(rc)
sys.exit(subprocess.call([sys.executable, f'{W}/tools/slim_server.py', f'{out}/Dreamcraft 26.3 V1.7.1 Server Pack.zip']))
