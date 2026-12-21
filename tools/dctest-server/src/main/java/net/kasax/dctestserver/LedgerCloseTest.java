package net.kasax.dctestserver;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;

/**
 * Test servers only (tools/dctest/crash1221_check.py): {@code /dctestfake ledgerclose <pos> <mode>} puts a chest at pos,
 * opens it for a fake player the way Ledger sees a real one (Ledger's position on the menu, a click that puts 3 paper with
 * custom data into the first slot) and closes it with {@code removed}, the call in which Ledger crashed the Dreamcraft
 * community server on 20.12. and 21.12.2026. Modes: {@code plain} (nothing else), {@code mutate} (the paper's custom data
 * changes in place after Ledger noted it, as some mods change items: Ledger's lookup of its own note then gives null) and
 * {@code foreign} (an entry Ledger cannot read is put into its note: Ledger throws a ClassCastException).
 */
final class LedgerCloseTest {
    private static final UUID ID = UUID.fromString("5a1e0c1d-0000-4000-8000-00000000c105");

    private LedgerCloseTest() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("ledgerclose").then(Commands.argument("pos", BlockPosArgument.blockPos())
                .then(Commands.argument("mode", StringArgumentType.word()).executes(ctx -> run(ctx.getSource(),
                        BlockPosArgument.getLoadedBlockPos(ctx, "pos"), StringArgumentType.getString(ctx, "mode")))));
    }

    private static int run(CommandSourceStack src, BlockPos pos, String mode) {
        ServerLevel level = src.getLevel();
        level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
        ChestBlockEntity chest = (ChestBlockEntity) level.getBlockEntity(pos);
        FakePlayer player = FakePlayer.get(level, new GameProfile(ID, "[QI Close Test]"));
        player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        String result;
        int before = -1;
        try {
            ChestMenu menu = ChestMenu.threeRows(7, player.getInventory(), chest);
            menu.getClass().getMethod("setPos", BlockPos.class).invoke(menu, pos); // as Ledger does when a block entity opens
            CompoundTag tag = new CompoundTag();
            tag.putInt("qi_close_test", 1);
            ItemStack paper = new ItemStack(Items.PAPER, 3);
            paper.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            menu.setCarried(paper);
            menu.clicked(0, 0, ContainerInput.PICKUP, player);
            Map<Object, Object> note = ledgerNote(menu);
            String noted = note == null ? "no note" : note.size() + " noted";
            if (mode.equals("mutate")) {
                CustomData data = menu.getSlot(0).getItem().get(DataComponents.CUSTOM_DATA);
                Field f = CustomData.class.getDeclaredField("tag");
                f.setAccessible(true);
                ((CompoundTag) f.get(data)).putInt("qi_close_test", 2); // changed in place after Ledger noted it
            } else if (mode.equals("foreign")) {
                if (note != null) note.put("not an item", 1);
            }
            before = ChestBlockEntity.getOpenCount(level, pos);
            menu.removed(player);
            result = "closed (" + noted + ")";
        } catch (Throwable t) {
            Throwable cause = t instanceof java.lang.reflect.InvocationTargetException ite ? ite.getCause() : t;
            result = "threw " + cause;
        }
        int after = ChestBlockEntity.getOpenCount(level, pos);
        String slot = chest.getItem(0).getCount() + " " + chest.getItem(0).getItem();
        String line = "[dctestfake] ledgerclose " + mode + ": " + result + "; open before " + before + " after " + after + "; chest slot 0: " + slot;
        src.sendSuccess(() -> Component.literal(line), false);
        return 1;
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> ledgerNote(AbstractContainerMenu menu) throws IllegalAccessException {
        for (Class<?> c = menu.getClass(); c != null; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getName().contains("changedStacks") && Map.class.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    return (Map<Object, Object>) f.get(menu);
                }
            }
        }
        return null;
    }
}
