package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import smilerryan.ryanware.RyanWare;

public class AutoWalkHome extends Module {
    private final SettingGroup sg = settings.getDefaultGroup();

    private final Setting<Double> x = sg.add(new DoubleSetting.Builder()
        .name("x").defaultValue(0).build()
    );

    private final Setting<Double> y = sg.add(new DoubleSetting.Builder()
        .name("y").defaultValue(64).build()
    );

    private final Setting<Double> z = sg.add(new DoubleSetting.Builder()
        .name("z").defaultValue(0).build()
    );

    private final Setting<Double> stopDist = sg.add(new DoubleSetting.Builder()
        .name("stop-distance")
        .defaultValue(1.5)
        .min(0.1)
        .build()
    );

    private boolean walking;

    public AutoWalkHome() {
        super(
            RyanWare.CATEGORY_MOVEMENT_COMBAT,
            RyanWare.modulePrefix_extras + "Auto-Walk-Home",
            "Walks to a position when no players are in render distance."
        );
    }

    @EventHandler
    private void onTick(TickEvent.Pre e) {
        if (mc.player == null || mc.level == null) return;

        if (hasAnyOtherPlayer()) {
            stop();
            return;
        }

        Vec3 target = new Vec3(x.get(), y.get(), z.get());
        if (mc.player.distanceToSqr(target) <= stopDist.get() * stopDist.get()) {
            stop();
            return;
        }

        lookAt(target);
        walk();
    }

    @Override
    public void onDeactivate() {
        stop();
    }

    private boolean hasAnyOtherPlayer() {
        for (Player p : mc.level.players()) {
            if (p != mc.player) return true;
        }
        return false;
    }

    private void walk() {
        mc.options.keyUp.setDown(true);
        mc.options.keySprint.setDown(true);
        walking = true;

        if (mc.player.horizontalCollision) mc.player.jumpFromGround();
    }

    private void stop() {
        if (!walking) return;
        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(false);
        walking = false;
    }

    private void lookAt(Vec3 t) {
        Vec3 e = mc.player.getEyePosition();
        double dx = t.x - e.x;
        double dz = t.z - e.z;
        double dy = t.y - e.y;

        double d = Math.sqrt(dx * dx + dz * dz);
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90));
        mc.player.setXRot((float) -Math.toDegrees(Math.atan2(dy, d)));
    }
}
