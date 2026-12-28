package smilerryan.ryanware.modules_standard;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import smilerryan.ryanware.RyanWare;

public class ElytraFly extends Module {
    private final Setting<Double> speed = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("speed")
        .description("Flying speed.")
        .defaultValue(1.0)
        .min(0.1)
        .sliderMin(0.1)
        .sliderMax(5)
        .build()
    );

    private final Setting<Boolean> antiCrash = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("anti-crash")
        .description("Slows down near walls and steep angles.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> autoPilot = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("auto-pilot")
        .description("Automatically fly forward when above height.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> autoPilotHeight = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("auto-pilot-height")
        .description("Auto-pilot activates above this Y level.")
        .defaultValue(150)
        .min(0)
        .sliderMin(0)
        .sliderMax(320)
        .build()
    );

    private final Vec3[] directions = new Vec3[] {
        new Vec3( 1,  0,  0), new Vec3(-1,  0,  0),
        new Vec3( 0,  0,  1), new Vec3( 0,  0, -1),
        new Vec3( 1,  0,  1), new Vec3(-1, 0, -1),
        new Vec3(-1, 0,  1), new Vec3( 1, 0, -1),
        new Vec3( 0, -1, 0) // down
    };

    private static final double MIN_SPEED = 0.1;
    private static final int ANTI_CRASH_RANGE = 3;
    private static final double CRASH_PITCH = 40; // degrees, if you're diving too steep

    public ElytraFly() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_standard + "Elytra-Fly", "Fly with Elytra at a set speed, with anti-crash and manual/auto control.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!mc.player.isFallFlying()) return;

        double baseSpeed = speed.get();
        double currentSpeed = baseSpeed;
        Vec3 moveVec = Vec3.ZERO;

        boolean isAuto = autoPilot.get() && mc.player.getY() > autoPilotHeight.get();

        if (isAuto) {
            moveVec = mc.player.getViewVector(1.0f);
        } else {
            boolean forward = mc.options.keyUp.isDown();
            boolean back    = mc.options.keyDown.isDown();
            boolean left    = mc.options.keyLeft.isDown();
            boolean right   = mc.options.keyRight.isDown();
            boolean up      = mc.options.keyJump.isDown();
            boolean down    = mc.options.keyShift.isDown();

            Vec3 input = Vec3.ZERO;

            if (forward || back || left || right) {
                float yaw = mc.player.getYRot() * ((float) Math.PI / 180F);
                Vec3 forwardVec = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
                Vec3 strafeVec  = new Vec3(-forwardVec.z, 0, forwardVec.x);

                if (forward) input = input.add(forwardVec);
                if (back)    input = input.subtract(forwardVec);
                if (left)    input = input.subtract(strafeVec);
                if (right)   input = input.add(strafeVec);
            }

            // Vertical control
            if (up) input = input.add(0, 1, 0);
            if (down) input = input.add(0, -1, 0);
            
            if (input.lengthSqr() > 0) {
                moveVec = input.normalize();
            } else {
                moveVec = Vec3.ZERO;
                currentSpeed = 0;
            }
        }

        if (antiCrash.get()) {
            AABB box = mc.player.getBoundingBox().inflate(0.5);
            double minFactor = 1.0;

            for (Vec3 dir : directions) {
                Vec3 norm = dir.normalize();
                for (int i = 1; i <= ANTI_CRASH_RANGE; i++) {
                    AABB checkBox = box.move(norm.scale(i));
                    if (!mc.level.noCollision(mc.player, checkBox)) {
                        double factor = (double) i / ANTI_CRASH_RANGE;
                        minFactor = Math.min(minFactor, factor);
                        break;
                    }
                }
            }

            currentSpeed = MIN_SPEED + (baseSpeed - MIN_SPEED) * minFactor;

            float pitch = mc.player.getXRot();
            if (pitch > CRASH_PITCH) {
                double steepFactor = 1.0 - Math.min((pitch - CRASH_PITCH) / 60.0, 1.0);
                currentSpeed *= steepFactor;
            }
        }

        Vec3 velocity = moveVec.scale(currentSpeed);
        mc.player.setDeltaMovement(velocity.x, velocity.y, velocity.z);
        mc.player.needsSync = true;
    }
}
