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
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.Explosion;

public class CrystalAura2 extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgSafety = settings.createGroup("Safety");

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

    // Safety settings
    private final Setting<Boolean> antiSuicide = sgSafety.add(new BoolSetting.Builder()
        .name("anti-suicide")
        .description("Prevents placing/breaking crystals that would kill you.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> minHealth = sgSafety.add(new DoubleSetting.Builder()
        .name("min-health")
        .description("Minimum health to allow crystal actions.")
        .defaultValue(8.0)
        .min(1.0)
        .max(20.0)
        .build()
    );

    private final Setting<Double> maxSelfDamage = sgSafety.add(new DoubleSetting.Builder()
        .name("max-self-damage")
        .description("Maximum damage to self allowed.")
        .defaultValue(6.0)
        .min(0.0)
        .max(20.0)
        .build()
    );

    private final Setting<Double> safetyDistance = sgSafety.add(new DoubleSetting.Builder()
        .name("safety-distance")
        .description("Minimum distance from crystals for safety.")
        .defaultValue(3.0)
        .min(1.0)
        .max(10.0)
        .build()
    );

    private int tickCounter = 0;

    public CrystalAura2() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_extras + "Crystal-Aura-2", "Automatically attacks with end crystals, but better and safer.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        if (++tickCounter < delay.get()) return;
        tickCounter = 0;

        // Check if we're healthy enough to engage
        if (antiSuicide.get() && mc.player.getHealth() <= minHealth.get()) {
            return;
        }

        if (breakCrystals.get()) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                if (entity instanceof EndCrystal) {
                    double distance = mc.player.distanceToSqr(entity);
                    if (distance <= range.get() * range.get()) {
                        // Safety check before breaking crystal
                        if (isSafeToBreakCrystal((EndCrystal) entity)) {
                            mc.gameMode.attack(mc.player, entity);
                            mc.player.swing(mc.player.getUsedItemHand(), mc.player.getItemInHand(mc.player.getUsedItemHand()).getInteractAnimation(), false);
                            return;
                        }
                    }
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
            if (bestPos != null && isSafeToPlaceCrystal(bestPos)) {
                InvUtils.swap(crystal.slot(), true);
                BlockUtils.place(bestPos, crystal, false, 0, !strictDirection.get());
            }
        }
    }

    private boolean isSafeToBreakCrystal(EndCrystal crystal) {
        if (!antiSuicide.get()) return true;
        
        Vec3 crystalPos = crystal.position();
        double distance = mc.player.position().distanceTo(crystalPos);
        
        // Don't break crystals too close to us
        if (distance < safetyDistance.get()) {
            return false;
        }
        
        // Calculate potential damage
        double damage = calculateCrystalDamage(crystalPos);
        
        // Don't break if it would deal too much damage or kill us
        return damage <= maxSelfDamage.get() && 
               mc.player.getHealth() - damage > 1.0;
    }

    private boolean isSafeToPlaceCrystal(BlockPos pos) {
        if (!antiSuicide.get()) return true;
        
        Vec3 crystalPos = new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        double distance = mc.player.position().distanceTo(crystalPos);
        
        // Don't place crystals too close to us
        if (distance < safetyDistance.get()) {
            return false;
        }
        
        // Calculate potential damage if this crystal were to explode
        double damage = calculateCrystalDamage(crystalPos);
        
        // Don't place if it would deal too much damage or kill us
        return damage <= maxSelfDamage.get() && 
               mc.player.getHealth() - damage > 1.0;
    }

    private double calculateCrystalDamage(Vec3 crystalPos) {
        Vec3 playerPos = mc.player.position();
        double distance = playerPos.distanceTo(crystalPos);
        
        if (distance > 12.0) return 0.0;
        
        // Simplified crystal damage calculation
        // Crystal explosions have power of 6.0
        double explosionPower = 6.0;
        double impact = (1.0 - (distance / (explosionPower * 2.0 + 1.0)));
        
        if (impact <= 0.0) return 0.0;
        
        // Base damage calculation
        double damage = (impact * impact + impact) * 7.0 * explosionPower + 1.0;
        
        // Account for armor and enchantments (simplified)
        // This is a rough approximation - actual calculation is more complex
        float armorReduction = mc.player.getArmorValue() * 0.04f;
        damage *= (1.0f - Math.min(armorReduction, 0.8f));
        
        return damage;
    }

    private BlockPos findBestCrystalPos(Player target) {
        BlockPos targetPos = target.blockPosition();
        double bestScore = -1;
        BlockPos bestPos = null;

        // Check a larger area around the target
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = -1; y <= 1; y++) {
                    BlockPos basePos = targetPos.offset(x, y, z);
                    BlockPos crystalPos = basePos.above();
                    
                    if (canPlaceCrystal(basePos, crystalPos)) {
                        double distance = mc.player.distanceToSqr(crystalPos.getX() + 0.5, crystalPos.getY(), crystalPos.getZ() + 0.5);
                        if (distance <= placeRange.get() * placeRange.get()) {
                            // Calculate damage to target vs damage to self
                            Vec3 crystalVec = new Vec3(crystalPos.getX() + 0.5, crystalPos.getY(), crystalPos.getZ() + 0.5);
                            double targetDamage = calculateCrystalDamageToEntity(crystalVec, target.position());
                            double selfDamage = calculateCrystalDamage(crystalVec);
                            
                            // Score based on damage ratio and distance
                            double score = targetDamage - (selfDamage * 2.0) - (distance * 0.1);
                            
                            if (score > bestScore) {
                                bestScore = score;
                                bestPos = crystalPos;
                            }
                        }
                    }
                }
            }
        }

        return bestPos;
    }

    private double calculateCrystalDamageToEntity(Vec3 crystalPos, Vec3 entityPos) {
        double distance = entityPos.distanceTo(crystalPos);
        
        if (distance > 12.0) return 0.0;
        
        double explosionPower = 6.0;
        double impact = (1.0 - (distance / (explosionPower * 2.0 + 1.0)));
        
        if (impact <= 0.0) return 0.0;
        
        return (impact * impact + impact) * 7.0 * explosionPower + 1.0;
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

        // Check for entities in the way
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