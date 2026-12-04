"""prepare_from_instance.py INSTANCE_DIR [JAR ...]: fill dctest's run dir (build/run/client) from a pack installed by
tools/prodtest/cf_install.py, when the build cache that tools/dc_prepare.py reads ($SP/packdb.json) is not there.
Copies every mod except Fabric API (the dev run brings its own), Neruina (its test mixins throw in a dev run) and
server-only mods, then the instance's config and wover-packs. Extra JARs replace instance jars with the same mod id
(e.g. this week's own mods)."""
import io, json, os, shutil, sys, zipfile
inst, extra = sys.argv[1], sys.argv[2:]
run = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'build', 'run', 'client')

def mod_id_env(path):
    try:
        fmj = json.loads(zipfile.ZipFile(path).read('fabric.mod.json').decode('utf-8', 'replace'), strict=False)
        return fmj.get('id'), fmj.get('environment', '*')
    except Exception:
        return None, '*'

os.makedirs(os.path.join(run, 'mods'), exist_ok=True)
for f in os.listdir(os.path.join(run, 'mods')):
    if f.endswith('.jar'): os.remove(os.path.join(run, 'mods', f))
replaced = {mod_id_env(j)[0] for j in extra}
n, skipped = 0, []
for f in sorted(os.listdir(os.path.join(inst, 'mods'))):
    p = os.path.join(inst, 'mods', f)
    if not f.endswith('.jar'): continue
    mid, env = mod_id_env(p)
    if mid in ('fabric-api', 'neruina') or env == 'server' or mid in replaced:
        skipped.append(f); continue
    shutil.copy(p, os.path.join(run, 'mods', f)); n += 1
for j in extra:
    shutil.copy(j, os.path.join(run, 'mods')); n += 1
for sub in ('config', 'wover-packs'):
    if os.path.isdir(os.path.join(inst, sub)):
        shutil.copytree(os.path.join(inst, sub), os.path.join(run, sub), dirs_exist_ok=True)
print('mods', n, 'left out', skipped)
