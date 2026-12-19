package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import smilerryan.ryanware.RyanWare;

import java.util.*;

public class TntCleaner extends Module {
    private final Queue<BlockPos> targets = new ArrayDeque<>();
    private final Random rand = new Random();
    private Vec3 returnPos = null;
    private Vec3 lastPlayerPos = null;

    public TntCleaner() {
        super(RyanWare.CATEGORY_EXTRAS, RyanWare.modulePrefix_extras + "TNT-Cleaner", "Mines nearby TNT blocks and returns to original position.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;

        if (targets.isEmpty()) {
            BlockPos found = findClosestTnt(mc.player.blockPosition(), 6);
            if (found != null) {
                if (returnPos == null) returnPos = mc.player.position(); // Save once
                targets.add(found);
                lastPlayerPos = mc.player.position();
            }
        }

        if (!targets.isEmpty()) {
            BlockPos pos = targets.peek();
            if (pos != null && !mc.level.isEmptyBlock(pos)) {
                lookAt(pos);

                // Teleport closer if stuck
                if (mc.player.position().distanceToSqr(lastPlayerPos) < 0.001) {
                    teleportCloser(pos);
                }
                lastPlayerPos = mc.player.position();

                if (isBlockReachable(pos)) {
                    mc.gameMode.continueDestroyBlock(pos, Direction.UP);
                    mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getItemInHand(InteractionHand.MAIN_HAND).getInteractAnimation(), false);

                    targets.poll(); // remove after mining

                    BlockPos chain = findClosestTnt(pos, 6);
                    if (chain != null) targets.add(chain);
                } else {
                    moveToBlock(pos);
                }
            } else {
                targets.poll(); // remove invalid/air blocks
            }
            return;
        }

        // Return to original position with teleport fallback
        if (returnPos != null) {
            if (mc.player.position().distanceToSqr(lastPlayerPos) < 0.001) {
                teleportCloser(returnPos);
            }
            lastPlayerPos = mc.player.position();

            moveToVec(returnPos);
            if (mc.player.position().distanceToSqr(returnPos) < 0.25) {
                returnPos = null; // Auto-reset once close enough
            }
        }
    }

// Overloaded teleportCloser for BlockPos
private void teleportCloser(BlockPos pos) {
    Vec3 target = Vec3.atCenterOf(pos).subtract(0, 1, 0);
    mc.player.setPos(target.x, target.y, target.z);
}

// Overloaded teleportCloser for Vec3
private void teleportCloser(Vec3 pos) {
    Vec3 target = pos.subtract(0, 1, 0);
    mc.player.setPos(target.x, target.y, target.z);
}


    private BlockPos findClosestTnt(BlockPos center, double range) {
        BlockPos closest = null;
        double closestDist = Double.MAX_VALUE;
        int r = (int) Math.ceil(range);
        BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();

        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    mut.set(center.getX() + x, center.getY() + y, center.getZ() + z);
                    if (mc.level.getBlockState(mut).getBlock() == Blocks.TNT) {
                        double dist = mc.player.distanceToSqr(mut.getX() + 0.5, mut.getY() + 0.5, mut.getZ() + 0.5);
                        if (dist < closestDist) {
                            closest = mut.immutable();
                            closestDist = dist;
                        }
                    }
                }
            }
        }

        return closest;
    }

    private boolean isBlockReachable(BlockPos pos) {
        return mc.player.distanceToSqr(Vec3.atCenterOf(pos)) <= 5.5 * 5.5;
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
        moveToVec(Vec3.atCenterOf(pos));
    }

    private void moveToVec(Vec3 target) {
        Vec3 playerPos = mc.player.position();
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

        // Always allow flight upward
        if (dy > 1.2) {
            mc.player.setDeltaMovement(mc.player.getDeltaMovement().x, 0.42, mc.player.getDeltaMovement().z);
        }
    }

    @Override
    public void onDeactivate() {
        returnPos = null;
        targets.clear();
        lastPlayerPos = null;
    }
}
