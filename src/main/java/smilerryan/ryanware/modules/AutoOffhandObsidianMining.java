package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import smilerryan.ryanware.RyanWare;

public class AutoOffhandObsidianMining extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> minProgress = sgGeneral.add(new DoubleSetting.Builder()
        .name("min-progress")
        .description("Swap when the obsidian is this close to breaking (0-1).")
        .defaultValue(0.75)
        .min(0.0)
        .max(1.0)
        .sliderRange(0.0, 1.0)
        .build()
    );

    private static final int OFFHAND_CONTAINER_SLOT = 45;

    private BlockPos progressTarget = null;
    private double progress = 0.0;

    public AutoOffhandObsidianMining() {
        super(
            RyanWare.CATEGORY_MOVEMENT_COMBAT,
            RyanWare.modulePrefix_extras + "Auto-Offhand-Obsidian-Mining",
            "Moves any pickaxe to your offhand just before obsidian breaks. It never swaps back."
        );
    }

    @Override
    public void onDeactivate() {
        progressTarget = null;
        progress = 0.0;
    }

    private boolean isPickaxe(ItemStack stack) {
        return !stack.isEmpty() && stack.typeHolder().is(ItemTags.PICKAXES);
    }

    private BlockPos currentTarget() {
        if (mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.BLOCK) return null;
        return ((BlockHitResult) mc.hitResult).getBlockPos();
    }

    private int findPickaxeSlot() {
        for (int i = 0; i < 9; i++) {
            if (isPickaxe(mc.player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    private void swapToOffhand(int inventorySlot) {
        if (mc.gameMode == null || mc.player == null) return;
        int containerId = mc.player.containerMenu.containerId;
        mc.gameMode.handleContainerInput(containerId, OFFHAND_CONTAINER_SLOT, inventorySlot, ContainerInput.SWAP, mc.player);
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;

        BlockPos target = currentTarget();
        boolean breaking = target != null
            && mc.options.keyAttack.isDown()
            && mc.gameMode.isDestroying()
            && mc.level.getBlockState(target).is(Blocks.OBSIDIAN);

        if (!breaking) {
            progressTarget = null;
            progress = 0.0;
            return;
        }

        if (target.equals(progressTarget)) {
            progress += mc.level.getBlockState(target).getDestroyProgress(mc.player, mc.level, target);
            if (progress > 1.0) progress = 1.0;
        } else {
            progressTarget = target;
            progress = mc.level.getBlockState(target).getDestroyProgress(mc.player, mc.level, target);
        }

        if (progress < minProgress.get()) return;
        if (isPickaxe(mc.player.getOffhandItem())) return;

        int slot = findPickaxeSlot();
        if (slot < 0) return;

        swapToOffhand(slot);
    }
}
