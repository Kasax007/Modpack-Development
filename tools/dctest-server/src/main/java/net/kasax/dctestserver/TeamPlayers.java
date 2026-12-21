package net.kasax.dctestserver;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Test servers only (tools/dctest/crash1221_check.py): players for testing commands that need several players online.
 * {@code /dctestteam spawn <name>} adds a fake player to the player list (so commands find it by name; it never joins
 * and gets no packets), {@code /dctestteam as <name> <command>} runs a command as it, and
 * {@code /dctestteam removeall} takes them out again. Everything such a player is told, and what its commands answer,
 * goes into the log as "[dctestteam] NAME got: ..." (with the commands of clickable words) and "[dctestteam] NAME result: ...".
 */
final class TeamPlayers {
    private static final Logger LOG = LoggerFactory.getLogger("dctestserver");
    private static final Map<String, Recording> PLAYERS = new LinkedHashMap<>();

    private TeamPlayers() {
    }

    /** A fake player that logs every message it gets. */
    static final class Recording extends FakePlayer {
        Recording(ServerLevel level, GameProfile profile) {
            super(level, profile);
        }

        @Override
        public void sendSystemMessage(Component message, boolean overlay) {
            LOG.info("[dctestteam] {} got: {}{}", getGameProfile().name(), message.getString(), clicks(message));
        }
    }

    static String clicks(Component message) {
        List<String> commands = new ArrayList<>();
        for (Component part : message.toFlatList()) {
            if (part.getStyle().getClickEvent() instanceof ClickEvent.RunCommand run) commands.add(run.command());
        }
        return commands.isEmpty() ? "" : " | clicks: " + String.join(" ; ", commands);
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("dctestteam")
                .then(Commands.literal("spawn").then(Commands.argument("name", StringArgumentType.word()).executes(ctx -> {
                    MinecraftServer server = ctx.getSource().getServer();
                    String name = StringArgumentType.getString(ctx, "name");
                    UUID id = UUID.nameUUIDFromBytes(("dctestteam:" + name).getBytes(StandardCharsets.UTF_8));
                    Recording p = new Recording(server.overworld(), new GameProfile(id, name));
                    p.setPos(0.5, 120, 0.5);
                    server.getPlayerList().getPlayers().add(p);
                    server.getPlayerList().getPlayersByUUID().put(id, p);
                    PLAYERS.put(name, p);
                    LOG.info("[dctestteam] spawned {} {}", name, id);
                    return 1;
                })))
                .then(Commands.literal("as").then(Commands.argument("name", StringArgumentType.word())
                        .then(Commands.argument("command", StringArgumentType.greedyString()).executes(ctx -> {
                            String name = StringArgumentType.getString(ctx, "name");
                            String command = StringArgumentType.getString(ctx, "command");
                            Recording p = PLAYERS.get(name);
                            if (p == null) {
                                LOG.info("[dctestteam] {} result: no such test player", name);
                                return 0;
                            }
                            CommandSourceStack source = p.createCommandSourceStack().withSource(new CommandSource() {
                                @Override
                                public void sendSystemMessage(Component message) {
                                    LOG.info("[dctestteam] {} result: {}{}", name, message.getString(), clicks(message));
                                }

                                @Override
                                public boolean acceptsSuccess() {
                                    return true;
                                }

                                @Override
                                public boolean acceptsFailure() {
                                    return true;
                                }

                                @Override
                                public boolean shouldInformAdmins() {
                                    return false;
                                }
                            });
                            LOG.info("[dctestteam] {} runs: /{}", name, command);
                            ctx.getSource().getServer().getCommands().performPrefixedCommand(source, command);
                            return 1;
                        }))))
                .then(Commands.literal("removeall").executes(ctx -> {
                    MinecraftServer server = ctx.getSource().getServer();
                    for (Recording p : PLAYERS.values()) {
                        server.getPlayerList().getPlayers().remove(p);
                        server.getPlayerList().getPlayersByUUID().remove(p.getUUID());
                    }
                    LOG.info("[dctestteam] removed {} test players", PLAYERS.size());
                    PLAYERS.clear();
                    return 1;
                }));
    }
}
