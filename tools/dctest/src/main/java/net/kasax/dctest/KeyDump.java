package net.kasax.dctest;

import com.google.gson.GsonBuilder;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.multiplayer.ServerList;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * -Pscene=keys -Pdump=FILE: writes every key binding of the game as JSON, for the key phase of release_check.py.
 *
 * For each binding: name, category, whether it is an F3 combination (category DEBUG, these share keys on purpose),
 * the default key, the key in the game and the key in options.txt on disk. Also the ids in the journal of Quest Icons'
 * key migrations (config/questsicons/applied_key_migrations.txt). The title screen is enough: Quest Icons runs its key
 * migrations when the client has started, before the first screen.
 *
 * At the end options.txt is saved once more, so that it holds every binding: release_check.py keeps it as the options of
 * this release, and the next release's check starts a game with it ("update with the player's old settings").
 */
public class KeyDump {
    static void run(ClientGameTestContext ctx) {
        ctx.waitTicks(40);
        Path gameDir = FabricLoader.getInstance().getGameDir();
        Map<String, String> onDisk = new LinkedHashMap<>();
        boolean optionsExisted = Files.isRegularFile(gameDir.resolve("options.txt"));
        try {
            if (optionsExisted) {
                for (String line : Files.readAllLines(gameDir.resolve("options.txt"))) {
                    if (!line.startsWith("key_")) continue;
                    int c = line.lastIndexOf(':');
                    if (c > 4) onDisk.put(line.substring(4, c), line.substring(c + 1));
                }
            }
        } catch (IOException e) {
            PackTest.LOG.info("[keys] options.txt: {}", e.toString());
        }
        List<Map<String, Object>> rows = ctx.computeOnClient(mc -> {
            List<Map<String, Object>> list = new ArrayList<>();
            for (KeyMapping km : mc.options.keyMappings) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("name", km.getName());
                row.put("category", km.getCategory().id().toString());
                row.put("debug", km.getCategory() == KeyMapping.Category.DEBUG);
                row.put("default", km.getDefaultKey().getName());
                row.put("key", km.saveString());
                row.put("saved", onDisk.get(km.getName()));
                list.add(row);
            }
            return list;
        });
        List<String> journal = new ArrayList<>();
        Path journalFile = FabricLoader.getInstance().getConfigDir().resolve("questsicons/applied_key_migrations.txt");
        try {
            if (Files.isRegularFile(journalFile)) {
                for (String line : Files.readAllLines(journalFile)) {
                    String s = line.strip();
                    if (!s.isEmpty() && !s.startsWith("#")) journal.add(s);
                }
            }
        } catch (IOException e) {
            PackTest.LOG.info("[keys] journal: {}", e.toString());
        }
        // The multiplayer list (servers.dat) as the game reads it: Quest Icons' default servers run at the same moment.
        List<Map<String, Object>> servers = ctx.computeOnClient(mc -> {
            ServerList list = new ServerList(mc);
            list.load();
            List<Map<String, Object>> l = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("name", list.get(i).name);
                row.put("ip", list.get(i).ip);
                l.add(row);
            }
            return l;
        });
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("options_existed", optionsExisted);
        out.put("journal", journal);
        out.put("servers", servers);
        out.put("bindings", rows);
        String dump = System.getProperty("dc.dump", "");
        if (dump.isEmpty()) {
            PackTest.LOG.info("[keys] no -Pdump given");
        } else {
            try {
                Files.writeString(Path.of(dump), new GsonBuilder().setPrettyPrinting().create().toJson(out));
                PackTest.LOG.info("[keys] {} bindings, journal {}, written to {}", rows.size(), journal, dump);
            } catch (IOException e) {
                PackTest.LOG.info("[keys] cannot write {}: {}", dump, e.toString());
            }
        }
        ctx.runOnClient(mc -> mc.options.save());
        ctx.waitTicks(5);
    }
}
