package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

import java.util.*;

import smilerryan.ryanware.RyanWare;

public class AutoMineNearbyBlocks extends Module {

    private final Setting<Double> searchDistance = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("search-distance")
        .description("Distance to search from you and from each mined block.")
        .defaultValue(6)
        .min(1)
        .sliderMax(32)
        .build()
    );

    private final Setting<Integer> breaksPerTick = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("breaks-per-tick")
        .description("Max blocks to break per tick.")
        .defaultValue(5)
        .min(1)
        .sliderMax(20)
        .build()
    );

    private final Setting<List<Block>> blocks = settings.getDefaultGroup().add(new BlockListSetting.Builder()
        .name("target-blocks")
        .description("Blocks to auto mine.")
        .build()
    );

    private final Setting<Boolean> autoToggle = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("auto-disable")
        .description("Disables when no more blocks are nearby.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> flyToReach = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("fly-to-reach")
        .description("Simulated flight (air jumps upward) to reach blocks.")
        .defaultValue(false)
        .build()
    );

    private final Queue<BlockPos> targets = new ArrayDeque<>();
    private final Random rand = new Random();

    public AutoMineNearbyBlocks() {
        super(RyanWare.CATEGORY_EXTRAS, RyanWare.modulePrefix_extras + "Auto-Mine-Nearby-Blocks", "Fast legit auto mines nearby visible selected blocks.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;

        if (targets.isEmpty()) {
            BlockPos found = findClosestVisibleBlockNear(mc.player.blockPosition(), searchDistance.get());
            if (found != null) {
                targets.add(found);
            } else if (autoToggle.get()) {
                toggle();
                return;
            }
        }

        int breaks = 0;
        while (!targets.isEmpty() && breaks < breaksPerTick.get()) {
            BlockPos pos = targets.poll();
            if (pos == null || mc.level.isEmptyBlock(pos)) continue;

            if (!canSee(pos)) continue;

            lookAt(pos);
            if (isBlockReachable(pos)) {
                mc.gameMode.continueDestroyBlock(pos, Direction.UP);
                mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getItemInHand(InteractionHand.MAIN_HAND).getInteractAnimation(), false);
                breaks++;

                BlockPos chain = findClosestVisibleBlockNear(pos, searchDistance.get());
                if (chain != null) targets.add(chain);
            } else {
                moveToBlock(pos);
                targets.add(pos);
                break;
            }
        }

        if (targets.isEmpty() && autoToggle.get()) toggle();
    }

    private BlockPos findClosestVisibleBlockNear(BlockPos center, double searchRange) {
        BlockPos closest = null;
        double closestDist = Double.MAX_VALUE;
        int r = (int) Math.ceil(searchRange);
        BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();

        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    mut.set(center.getX() + x, center.getY() + y, center.getZ() + z);
                    if (!mc.level.isEmptyBlock(mut) && blocks.get().contains(mc.level.getBlockState(mut).getBlock())) {
                        double dist = mc.player.distanceToSqr(mut.getX() + 0.5, mut.getY() + 0.5, mut.getZ() + 0.5);
                        if (dist < closestDist && canSee(mut)) {
                            closest = mut.immutable();
                            closestDist = dist;
                        }
                    }
                }
            }
        }

        return closest;
    }

    private boolean canSee(BlockPos pos) {
        Vec3 eye = mc.player.getEyePosition(1f);
        Vec3 blockCenter = Vec3.atCenterOf(pos);

        BlockHitResult result = mc.level.clip(new ClipContext(
            eye, blockCenter,
            ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE,
            mc.player
        ));

        return result.getType() == HitResult.Type.BLOCK && result.getBlockPos().equals(pos);
    }

    private boolean isBlockReachable(BlockPos pos) {
        double reachDistance = 4.5;
        Vec3 eyePos = mc.player.getEyePosition(1f);
        Vec3 blockCenter = Vec3.atCenterOf(pos);

        if (eyePos.distanceTo(blockCenter) > reachDistance) return false;

        BlockHitResult result = mc.level.clip(new ClipContext(
            eyePos, blockCenter,
            ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE,
            mc.player
        ));

        return result.getType() == HitResult.Type.BLOCK && result.getBlockPos().equals(pos);
    }

    private void lookAt(BlockPos pos) {
        Vec3 center = Vec3.atCenterOf(pos);
        Vec3 eye = mc.player.getEyePosition(1f);
        Vec3 delta = center.subtract(eye);
        double distXZ = Math.sqrt(delta.x * delta.x + delta.z * delta.z);

        float yaw = (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, distXZ));

        mc.player.setYRot(smooth(mc.player.getYRot(), yaw));
        mc.player.setXRot(smooth(mc.player.getXRot(), pitch));
    }

    private float smooth(float current, float target) {
        float diff = Mth.wrapDegrees(target - current);
        float randomness = (float) ((rand.nextDouble() - 0.5) * 0.5);
        return current + diff * 0.2f + randomness;
    }

    private void moveToBlock(BlockPos pos) {
        Vec3 playerPos = mc.player.position();
        Vec3 target = Vec3.atCenterOf(pos);
        double dx = target.x - playerPos.x;
        double dz = target.z - playerPos.z;
        double dy = target.y - playerPos.y;

        double distXZ = Math.sqrt(dx * dx + dz * dz);
        double speed = 0.06 + rand.nextDouble() * 0.02;

        if (distXZ > 0.3) {
            double angle = Math.atan2(dz, dx);
            double vx = Math.cos(angle) * speed;
            double vz = Math.sin(angle) * speed;
            mc.player.setDeltaMovement(vx, mc.player.getDeltaMovement().y, vz);
        }

        if (dy > 0.5 && mc.player.getDeltaMovement().y <= 0.01) {
            mc.player.jumpFromGround();
        }

        if (flyToReach.get() && dy > 1.2) {
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().x, 0.42, mc.player.getDeltaMovement().z);
        }
    }
}
