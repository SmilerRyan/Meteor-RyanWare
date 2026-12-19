package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import smilerryan.ryanware.RyanWare;

import java.util.ArrayList;
import java.util.List;

public class AutoRingBells extends Module {

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    
    private final Setting<Boolean> lookAtBell = sgGeneral.add(new BoolSetting.Builder()
        .name("look-at-bell")
        .description("Whether to look at the bell before ringing it.")
        .defaultValue(true)
        .build()
    );
    
    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Whether to ring closest bell or all bells in range.")
        .defaultValue(Mode.Closest)
        .build()
    );

    public enum Mode {
        Closest,
        All
    }

    public AutoRingBells() {
        super(smilerryan.ryanware.RyanWare.CATEGORY_EXTRAS, RyanWare.modulePrefix_extras + "Auto-Ring-Bells", "Automatically looks at and clicks the nearest or all bells.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;

        // Find all bells in range
        List<BlockPos> bellsInRange = new ArrayList<>();
        int radius = 6;
        BlockPos playerPos = mc.player.blockPosition();
        
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos checkPos = playerPos.offset(x, y, z);
                    if (mc.level.getBlockState(checkPos).getBlock() == Blocks.BELL) {
                        bellsInRange.add(checkPos);
                    }
                }
            }
        }

        if (bellsInRange.isEmpty()) return;

        // Handle different modes
        if (mode.get() == Mode.Closest) {
            // Find closest bell
            BlockPos closestBell = null;
            double closestDist = Double.MAX_VALUE;
            for (BlockPos bell : bellsInRange) {
                double dist = mc.player.distanceToSqr(bell.getX() + 0.5, bell.getY() + 0.5, bell.getZ() + 0.5);
                if (dist < closestDist) {
                    closestDist = dist;
                    closestBell = bell;
                }
            }
            ringBell(closestBell);
        } else {
            // Ring all bells
            for (BlockPos bell : bellsInRange) {
                ringBell(bell);
            }
        }
    }

    private void ringBell(BlockPos bellPos) {
        if (lookAtBell.get()) {
            Vec3 lookPos = new Vec3(bellPos.getX() + 0.5, bellPos.getY() + 0.5, bellPos.getZ() + 0.5);
            Vec3 eyes = mc.player.getEyePosition();
            double dx = lookPos.x - eyes.x;
            double dy = lookPos.y - eyes.y;
            double dz = lookPos.z - eyes.z;
            float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
        }

        Direction direction = getDirectionFromPlayer(bellPos);
        BlockHitResult hitResult = new BlockHitResult(
            new Vec3(bellPos.getX() + 0.5, bellPos.getY() + 0.5, bellPos.getZ() + 0.5),
            direction,
            bellPos,
            false
        );
        
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hitResult);
        mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getItemInHand(InteractionHand.MAIN_HAND).getInteractAnimation(), false);
    }

    private Direction getDirectionFromPlayer(BlockPos pos) {
        Vec3 playerPos = mc.player.position();
        Vec3 blockPos = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        
        double dx = playerPos.x - blockPos.x;
        double dz = playerPos.z - blockPos.z;
        
        if (Math.abs(dx) > Math.abs(dz)) {
            return dx > 0 ? Direction.WEST : Direction.EAST;
        } else {
            return dz > 0 ? Direction.NORTH : Direction.SOUTH;
        }
    }
}