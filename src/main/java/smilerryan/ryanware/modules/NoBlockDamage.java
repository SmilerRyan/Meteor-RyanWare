package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import smilerryan.ryanware.RyanWare;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class NoBlockDamage extends Module {

    public NoBlockDamage() {
        super(RyanWare.CATEGORY_EXTRAS,
            RyanWare.modulePrefix_extras + "No-Block-Damage",
            "Prevents elytra collision damage.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;
        if (!mc.player.isFallFlying()) return;
        if (mc.player.getAbilities().instabuild) return;

        Vec3 velocity = mc.player.getDeltaMovement();
        if (velocity.lengthSqr() < 0.15) return;

        if (willCollideNextTick(velocity)) {
            // near-zero speed to fully negate damage
            mc.player.setDeltaMovement(
                velocity.x * 0.1,
                velocity.y * 0.1,
                velocity.z * 0.1
            );
        }
    }

    private boolean willCollideNextTick(Vec3 velocity) {
        AABB box = mc.player.getBoundingBox();

        // Expand in actual movement direction (critical)
        AABB future = box.inflate(velocity.x, velocity.y, velocity.z);

        // THIS is the vanilla collision query
        return mc.level.getBlockCollisions(mc.player, future).iterator().hasNext();
    }
}
