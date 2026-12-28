package smilerryan.ryanware.modules.crystal_anchor_etc;

import smilerryan.ryanware.RyanWare;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.entity.TargetUtils;
import meteordevelopment.meteorclient.utils.entity.SortPriority;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

public class CrystalAura3 extends Module {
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

    private int tickCounter = 0;

    public CrystalAura3() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_extras + "crystal-aura-3", "Automatically attacks with end crystals.");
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

            BlockPos targetPos = target.blockPosition().below();
            BlockPos[] offsets = {
                targetPos.north(), targetPos.east(), targetPos.south(), targetPos.west(), targetPos
            };

            for (BlockPos pos : offsets) {
                BlockPos crystalPos = pos.above();
                if ((mc.level.getBlockState(pos).getBlock() == Blocks.OBSIDIAN || mc.level.getBlockState(pos).getBlock() == Blocks.BEDROCK)
                    && mc.level.isEmptyBlock(crystalPos) && mc.level.isEmptyBlock(crystalPos.above())) {

                    FindItemResult crystal = InvUtils.findInHotbar(Items.END_CRYSTAL);
                    if (!crystal.found()) return;

                    InvUtils.swap(crystal.slot(), true);
                    BlockUtils.place(crystalPos, crystal, false, 0, true);
                    return;
                }
            }
        }
    }
}
