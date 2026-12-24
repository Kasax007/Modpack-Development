# Weekly CurseForge round

`weekly_upload.py PLAN.json STATE.json` uploads the mods of a plan, waits for CurseForge's approval, builds the packs
from their previous versions with `../repack.py`, checks every manifest file (HTTP 307 on the download address),
uploads each pack plus its server pack (as additional file) and waits for the approval. `STATE.json` keeps the file
ids, so a second run continues where the first stopped and never uploads a file twice.

The server pack (about 450 MB) is retried up to five times. A connection reset in the middle of the upload counts as
a failed attempt, and before every attempt the script checks the client file's additional files for one with the
server pack's display name, so a pack that arrived despite the reset is not uploaded twice.

The CurseForge token is not in any file: the session's network proxy adds the `X-Api-Token` header for
`minecraft.curseforge.com` (a network secret of the cloud environment).

Plan (`plan-<date>.json`):
- `mods`: name, CurseForge project id, jar, changelog (markdown), display name. Game versions from `versions`
  (26.3 = 17045, Fabric 7499, Client 9638, Server 9639, Java 25 14454), relations from `relations`.
- `packs`: project, new version, the file ids of the previous client zip and server pack, `files` (project id of a mod
  in the manifest → name of the mod in `mods`), `server_jars` (mods whose jar replaces the old one in the server pack),
  changelog, display names, optional zip file names and server changelog text, optional `overlay` (a folder laid out
  like `pack/overrides` whose files replace or join the pack's, e.g. changed quests; see `repack.py --overlay`),
  optional `server_nojar` (mod id → reason: leaves the server pack only) and `readme_sub` (wording of its README),
  optional `extra_files` (mods of other authors: project id → CurseForge file id) with `extra_server_jars` (the same
  files as jars, for the server pack). `mods` may be empty for a pack-only update.
  Every pack is compared with its previous version (`lost_settings.py OLD.zip NEW.zip`, also usable by hand): a file or
  a setting (JSON, TOML, properties) that has gone missing stops the run, in the dry run already. What has to go on purpose
  is named in the plan's `lost_ok`, exactly as the script prints it.
  A server pack just above the 499.5 MiB that the script allows is packed again more tightly (`tools/zipsqueeze.py`, needs
  `pip install zopfli`, same files, about 0.3 % smaller); if that is not enough, leave out mods with `server_nojar`.
  Pack game versions: `pack_versions`.

Before the run: build the jars (`./gradlew build -x test` with Java 25 in each mod repo) and commit the release branches.

**Every Dreamcraft version must pass the release check before it is uploaded** (since V1.6.11, after a player could
not craft):
1. Upload the new mods first: a plan with `"packs": []` and the same state file.
2. `weekly_upload.py PLAN STATE --dry-run` builds the client zip and the server pack in `work_dir`. Mods already in
   the state get their real file ids, so these are the zips that go out (checked on V1.6.11: same entries and CRCs as
   the upload). A mod not uploaded yet gets the previous file id as a stand-in, which the log shows. A dry run never
   uploads and writes no state.
3. `tools/dctest/release_check.py` on exactly these two zips (see `tools/dctest/README.md`, about 50 minutes). It
   also compares the release with the last one (quest ids, mods, registries, the last release's world).
4. Upload only when its report says PASS: `weekly_upload.py PLAN STATE --built` sends the two zips of the dry run byte for
   byte (since V1.9.0; without `--built` it builds the same zips again, which takes ten minutes for the server pack).
   The changelog of every pack version needs a section "How to update your server" with the steps for server owners
   (`weekly_upload.py` refuses a pack without it). If the steps or the layout of the server pack changed, follow them with
   `tools/dctest/update_steps.py OLD_SERVER_PACK.zip NEW_SERVER_PACK.zip --out DIR` (about 5 minutes).
5. After the upload: `release_check.py --promote <out>` stores this release as the baseline of the next check (in the
   Archive, `research/dreamcraft-releases/<version>`; commit it there).
After it: mark the server packs on CurseForge by hand (the API has no field for it), create the Challenge Craft GitHub
release (`gh api -X POST repos/Kasax007/Kasax_Challenge_Craft/actions/workflows/publish.yml/dispatches -f ref=<branch>`),
fast-forward the `26.3` branches of Beach Craft, Quest Icons and Tamacraft.
