package net.kasax.dctestserver;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.UUID;

/**
 * Test servers only (tools/dctest/ledger_check.py): {@code /dctestfake break <pos> <uuid> <name>} lets a Fabric fake player
 * with that profile break the block, the way machines of other mods break blocks. Such a player never joins the server.
 */
public class FakeActions implements DedicatedServerModInitializer {
    @Override
    public void onInitializeServer() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
                Commands.literal("dctestfake").then(LedgerCloseTest.node()).then(Commands.literal("break")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("uuid", UuidArgument.uuid())
                                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                                .executes(ctx -> {
                                                    ServerLevel level = ctx.getSource().getLevel();
                                                    BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
                                                    UUID id = UuidArgument.getUuid(ctx, "uuid");
                                                    String name = StringArgumentType.getString(ctx, "name");
                                                    FakePlayer player = FakePlayer.get(level, new GameProfile(id, name));
                                                    String block = level.getBlockState(pos).getBlock().toString();
                                                    boolean broken = player.gameMode.destroyBlock(pos);
                                                    ctx.getSource().sendSuccess(() -> Component.literal("[dctestfake] " + name + " broke "
                                                            + block + " at " + pos.toShortString() + ": " + broken), false);
                                                    return broken ? 1 : 0;
                                                })))))));
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(TeamPlayers.node()));
    }
}
