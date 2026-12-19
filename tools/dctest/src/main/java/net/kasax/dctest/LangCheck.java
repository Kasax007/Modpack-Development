package net.kasax.dctest;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;

/**
 * -Pscene=lang -Plangs=ko_kr,vi_vn: switches the language on the title screen like the language menu does (selected
 * language, options, resource reload) and checks that the game then speaks it: vanilla keys and keys of mods must not
 * come out as raw keys. After a player report (19.12.2026): Korean showed only raw keys such as gui.done. One mod's
 * broken lang/ko_kr.json (Chalk 3.2.0: a missing comma) is enough, Minecraft 26.3 only catches IOException per file.
 * Logs "[lang] CHECK &lt;code&gt;: ... PASS|FAIL" per language, then goes back to English.
 */
public class LangCheck {
    /** Vanilla keys (must translate in every language) and keys of a few mods (may fall back to English). */
    static final String[] VANILLA = {"gui.done", "gui.cancel", "menu.singleplayer", "menu.multiplayer", "menu.options",
            "options.language", "item.minecraft.diamond", "block.minecraft.stone"};
    static final String[] MODS = {"item.chalk.white_chalk", "item.debugify.dummy", "itemGroup.questsicons.quest_icons"};

    static void run(ClientGameTestContext ctx) {
        ctx.waitTicks(20);
        // the language of options.txt at the game start (the player's case: Korean chosen, game started again)
        String selected = ctx.computeOnClient(mc -> mc.getLanguageManager().getSelected());
        String start = report(ctx, "start");
        if (!selected.startsWith("en_")) {
            check(selected + " at the game start", start, selected);
            ctx.takeScreenshot("lang_start_" + selected);
        }
        for (String code : System.getProperty("dc.langs", "ko_kr").split(",")) {
            switchTo(ctx, code);
            String line = report(ctx, code);
            check(code + " switched in the game", line, code);
            ctx.takeScreenshot("lang_" + code);
        }
        switchTo(ctx, "en_us");
        report(ctx, "en_us (back)");
    }

    static void check(String label, String line, String code) {
        int raw = Integer.parseInt(line.replaceAll(".*vanilla raw (\\d+)/.*", "$1"));
        boolean translated = !line.contains("gui.done=Done |") || code.startsWith("en_");
        PackTest.LOG.info("[lang] CHECK {}: vanilla text in the language, no raw keys {}", label,
                raw == 0 && translated ? "PASS" : "FAIL");
    }

    static void switchTo(ClientGameTestContext ctx, String code) {
        // what LanguageSelectScreen does on "Done"
        ctx.runOnClient(mc -> {
            mc.getLanguageManager().setSelected(code);
            mc.options.languageCode = code;
            mc.reloadResourcePacks();
            mc.options.save();
        });
        ctx.waitTicks(2);
        ctx.waitFor(mc -> mc.gui.overlay() == null, 20 * 600);
        ctx.waitTicks(20);
    }

    static String report(ClientGameTestContext ctx, String label) {
        String line = ctx.computeOnClient(mc -> {
            StringBuilder sb = new StringBuilder();
            sb.append("selected ").append(mc.getLanguageManager().getSelected())
                    .append(" | language object ").append(Language.getInstance().getClass().getName());
            int raw = 0;
            for (String k : VANILLA) {
                String v = I18n.get(k);
                if (v.equals(k)) raw++;
                sb.append(" | ").append(k).append('=').append(v);
            }
            sb.append(" | vanilla raw ").append(raw).append('/').append(VANILLA.length);
            for (String k : MODS) {
                sb.append(" | ").append(k).append('=').append(I18n.get(k));
            }
            return sb.toString();
        });
        PackTest.LOG.info("[lang] {}: {}", label, line);
        return line;
    }
}
