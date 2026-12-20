# dctest-server

A test-server only mod for `tools/dctest/ledger_check.py`, never on a real server and never in the pack.

`/dctestfake break <pos> <uuid> <name>` lets a Fabric fake player with that profile break the block, the way the
machines of other mods break blocks. Such a player never joins the server, which is what stopped Ledger 1.3.25 on the
community server (19.12.2026).

Build: `JAVA_HOME=/opt/jdk25/jdk-25.0.5.1+2 sh ./gradlew build --no-daemon` (jar in `build/libs/`).
