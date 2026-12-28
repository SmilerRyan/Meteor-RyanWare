package smilerryan.ryanware.modules.crystal_anchor_etc;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.entity.TargetUtils;
import meteordevelopment.meteorclient.utils.entity.SortPriority;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import smilerryan.ryanware.RyanWare;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.block.Blocks;

public class CrystalAura extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> range = sgGeneral.add(new DoubleSetting.Builder()
        .name("range")
        .description("Attack range.")
        .defaultValue(4.5)
        .min(0)
        .sliderMax(6)
        .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("attack-delay")
        .description("Ticks between attacks.")
        .defaultValue(2)
        .min(0)
        .sliderMax(20)
        .build()
    );

    private final Setting<Boolean> placeCrystals = sgGeneral.add(new BoolSetting.Builder()
        .name("place")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> breakCrystals = sgGeneral.add(new BoolSetting.Builder()
        .name("break")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> placeRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("place-range")
        .description("Range for placing crystals.")
        .defaultValue(4.0)
        .min(0)
        .sliderMax(6)
        .build()
    );

    private final Setting<Boolean> strictDirection = sgGeneral.add(new BoolSetting.Builder()
        .name("strict-direction")
        .description("Only place when looking at the block.")
        .defaultValue(false)
        .build()
    );

    private int tickCounter = 0;

    public CrystalAura() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_extras + "Crystal-Aura", "Automatically attacks with end crystals.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        if (++tickCounter < delay.get()) return;
        tickCounter = 0;

        if (breakCrystals.get()) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity instanceof EndCrystal && mc.player.distanceToSqr(entity) <= range.get() * range.get()) {
                    mc.gameMode.attack(mc.player, entity);
                    mc.player.swing(mc.player.getUsedItemHand(), mc.player.getItemInHand(mc.player.getUsedItemHand()).getInteractAnimation(), false);
                    return;
                }
            }
        }

        if (placeCrystals.get()) {
            Player target = TargetUtils.getPlayerTarget(range.get(), SortPriority.LowestDistance);
            if (target == null) return;

            // Check if we have crystals before doing expensive calculations
            FindItemResult crystal = InvUtils.findInHotbar(Items.END_CRYSTAL);
            if (!crystal.found()) return;

            BlockPos bestPos = findBestCrystalPos(target);
            if (bestPos != null) {
                InvUtils.swap(crystal.slot(), true);
                BlockUtils.place(bestPos, crystal, false, 0, !strictDirection.get());
            }
        }
    }

    private BlockPos findBestCrystalPos(Player target) {
        BlockPos targetPos = target.blockPosition();
        double bestDistance = Double.MAX_VALUE;
        BlockPos bestPos = null;

        // Check a larger area around the target
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = -1; y <= 1; y++) {
                    BlockPos basePos = targetPos.offset(x, y, z);
                    BlockPos crystalPos = basePos.above();
                    
                    if (canPlaceCrystal(basePos, crystalPos)) {
                        double distance = mc.player.distanceToSqr(crystalPos.getX() + 0.5, crystalPos.getY(), crystalPos.getZ() + 0.5);
                        if (distance <= placeRange.get() * placeRange.get() && distance < bestDistance) {
                            bestDistance = distance;
                            bestPos = crystalPos;
                        }
                    }
                }
            }
        }

        return bestPos;
    }

    private boolean canPlaceCrystal(BlockPos basePos, BlockPos crystalPos) {
        // Check if base block is obsidian or bedrock
        if (!(mc.level.getBlockState(basePos).getBlock() == Blocks.OBSIDIAN || 
              mc.level.getBlockState(basePos).getBlock() == Blocks.BEDROCK)) {
            return false;
        }

        // Check if crystal position and above are air
        if (!mc.level.isEmptyBlock(crystalPos) || !mc.level.isEmptyBlock(crystalPos.above())) {
            return false;
        }

        // Check for entities in the way (most important fix)
        AABB crystalBox = new AABB(crystalPos);
        if (!mc.level.getEntities((Entity) null, crystalBox).isEmpty()) {
            return false;
        }

        // Check the space above as well for entities
        AABB aboveBox = new AABB(crystalPos.above());
        if (!mc.level.getEntities((Entity) null, aboveBox).isEmpty()) {
            return false;
        }

        return true;
    }
}