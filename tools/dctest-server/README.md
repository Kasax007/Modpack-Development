# dctest-server

A test-server only mod for `tools/dctest/ledger_check.py` and `tools/dctest/crash1221_check.py`, never on a real server
and never in the pack.

`/dctestfake break <pos> <uuid> <name>` lets a Fabric fake player with that profile break the block, the way the
machines of other mods break blocks. Such a player never joins the server, which is what stopped Ledger 1.3.25 on the
community server (19.12.2026).

`/dctestfake ledgerclose <pos> plain|mutate|foreign` (since 21.12.2026) puts a chest at pos, opens it for a fake
player the way Ledger sees a player (Ledger's position on the menu, a click that puts 3 paper into the first slot) and
closes the menu with `removed`, the call in which Ledger crashed the community server on 20.12. and 21.12.2026:
`mutate` changes the paper's custom data in place after Ledger noted it, `foreign` puts an entry Ledger cannot read
into its note. The answer line gives the result, the chest's open count before and after, and the first slot.

`/dctestteam spawn <name>`, `/dctestteam as <name> <command>`, `/dctestteam removeall` (since 21.12.2026): test players
in the player list (found by name, they never join and get no packets) for commands that need several players online.
Their messages and command answers go into the log as `[dctestteam] NAME got: ...` / `NAME result: ...`, with the
commands of clickable words. Only on a server with Fabric API and the mod under test: Open Parties and Claims crashed
the full pack on such players (its per-player task was never set up).

Build: `JAVA_HOME=/opt/jdk25/jdk-25.0.5.1+2 sh ./gradlew build --no-daemon` (jar in `build/libs/`).
