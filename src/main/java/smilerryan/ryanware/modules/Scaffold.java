package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import smilerryan.ryanware.RyanWare;

import java.util.List;

public class Scaffold extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .defaultValue(Mode.Hand)
        .build());

    private final Setting<List<Item>> specificItem = sgGeneral.add(new ItemListSetting.Builder()
        .name("specific-item")
        .defaultValue(List.of())
        .visible(() -> mode.get() == Mode.Specific)
        .build());

    private final Setting<Boolean> placeBelow = sgGeneral.add(new BoolSetting.Builder()
        .name("place-below")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> placeAbove = sgGeneral.add(new BoolSetting.Builder()
        .name("place-above")
        .defaultValue(false)
        .build());

    private final Setting<Integer> placeOffset = sgGeneral.add(new IntSetting.Builder()
        .name("place-offset")
        .defaultValue(1)
        .min(1)
        .sliderMax(10)
        .build());

    private final Setting<Integer> radius = sgGeneral.add(new IntSetting.Builder()
        .name("radius")
        .defaultValue(0)
        .min(0)
        .sliderMax(6)
        .build());

    private final Setting<Integer> blocksPerTick = sgGeneral.add(new IntSetting.Builder()
        .name("blocks-per-tick")
        .defaultValue(1)
        .min(1)
        .sliderMax(10)
        .build());


    public Scaffold() {
        super(
            RyanWare.CATEGORY_MOVEMENT_COMBAT,
            RyanWare.modulePrefix_extras + "Scaffold",
            "Places blocks below or above the player."
        );
    }


    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;

        FindItemResult item;

        if (mode.get() == Mode.Hand) {
            ItemStack stack = mc.player.getMainHandItem();
            if (!(stack.getItem() instanceof BlockItem)) return;

            item = InvUtils.findInHotbar(stack.getItem());
            if (!item.found()) return;
        } else {
            if (specificItem.get().isEmpty()) return;

            Item selected = specificItem.get().get(0);
            item = InvUtils.find(selected);

            if (!item.found()) return;

            int selectedSlot = mc.player.getInventory().getSelectedSlot();

            if (item.isOffhand()) return;

            InvUtils.move().from(item.slot()).toHotbar(selectedSlot);

            item = InvUtils.findInHotbar(selected);
            if (!item.found()) return;
        }

        int placed = 0;

        BlockPos feet = mc.player.blockPosition();

        if (placeBelow.get()) {
            BlockPos base = feet.below(placeOffset.get());

            for (int x = -radius.get(); x <= radius.get(); x++) {
                for (int z = -radius.get(); z <= radius.get(); z++) {
                    if (placed >= blocksPerTick.get()) break;

                    if (place(base.offset(x, 0, z), item)) {
                        placed++;
                    }
                }

                if (placed >= blocksPerTick.get()) break;
            }
        }

        if (placeAbove.get() && placed < blocksPerTick.get()) {
            BlockPos base = feet.above(placeOffset.get());

            for (int x = -radius.get(); x <= radius.get(); x++) {
                for (int z = -radius.get(); z <= radius.get(); z++) {
                    if (placed >= blocksPerTick.get()) break;

                    if (place(base.offset(x, 0, z), item)) {
                        placed++;
                    }
                }

                if (placed >= blocksPerTick.get()) break;
            }
        }
    }

    private boolean place(BlockPos pos, FindItemResult item) {
        if (!mc.level.getBlockState(pos).canBeReplaced()) return false;

        BlockPos neighbour = pos.below();

        if (mc.level.getBlockState(neighbour).isAir()) return false;

        BlockUtils.place(pos, item, true, 50, true, true, false);

        return true;
    }

    public enum Mode {
        Hand,
        Specific
    }
}