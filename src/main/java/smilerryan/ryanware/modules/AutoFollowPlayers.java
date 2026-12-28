package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import smilerryan.ryanware.RyanWare;

import java.util.List;

public class AutoFollowPlayers extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public enum FollowMode {
        Everyone, Friends, Specific, EveryoneExceptSpecific
    }

    private final Setting<FollowMode> followMode = sgGeneral.add(new EnumSetting.Builder<FollowMode>()
        .name("follow-mode")
        .description("Who to follow.")
        .defaultValue(FollowMode.Everyone)
        .build()
    );

    private final Setting<List<String>> playerList = sgGeneral.add(new StringListSetting.Builder()
        .name("player-list")
        .description("Specific players to follow or ignore (depending on mode).")
        .defaultValue()
        .build()
    );

    private final Setting<Double> minDistance = sgGeneral.add(new DoubleSetting.Builder()
        .name("min-distance")
        .description("Minimum distance to stay away from players.")
        .defaultValue(2.0)
        .min(0.0)
        .build()
    );

    private final Setting<Boolean> legitMode = sgGeneral.add(new BoolSetting.Builder()
        .name("legit-mode")
        .description("If enabled, behaves like walking/jumping. If disabled, flies directly toward players in 3D.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> ignoreWalls = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-walls")
        .description("Follow players even if they are behind walls.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Double> speed = sgGeneral.add(new DoubleSetting.Builder()
        .name("speed")
        .defaultValue(0.3)
        .min(0.01)
        .sliderMax(2.0)
        .build()
    );

    private boolean walking = false;

    public AutoFollowPlayers() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_extras + "Auto-Follow-Players", "Locks view on and follows players.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.level == null || mc.player == null) return;

        Player target = findClosestPlayer();
        if (target == null) {
            stopKeys();
            return;
        }

        lookAt(target.getEyePosition());

        double dist = mc.player.distanceToSqr(target);

        if (dist <= minDistance.get() * minDistance.get()) {
            stopKeys();
            mc.player.setDeltaMovement(0, mc.player.getDeltaMovement().y, 0);
            return;
        }

        if (legitMode.get()) {
            // Normal walk mode
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
            walking = true;

            if (mc.player.horizontalCollision) mc.player.jumpFromGround();
        } else {
            // SAFE POSITION ACCESS (NO getPos())
            double dx = target.getX() - mc.player.getX();
            double dy = target.getY() - mc.player.getY();
            double dz = target.getZ() - mc.player.getZ();

            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len == 0) return;

            Vec3 vel = new Vec3(dx / len, dy / len, dz / len)
                .scale(speed.get());

            mc.player.setDeltaMovement(vel);

            // Stop pressing keys so they don’t interfere
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            mc.options.keyJump.setDown(false);
            mc.options.keyShift.setDown(false);

            walking = false;
        }
    }

    private Player findClosestPlayer() {
        Player closest = null;
        double best = Double.MAX_VALUE;

        for (Player p : mc.level.players()) {
            if (p == mc.player) continue;
            if (p.isSpectator()) continue;

            if (!ignoreWalls.get() && !mc.player.hasLineOfSight(p)) continue;
            if (!passesFilter(p)) continue;

            double d = mc.player.distanceToSqr(p);
            if (d < best) {
                best = d;
                closest = p;
            }
        }
        return closest;
    }

    private boolean passesFilter(Player player) {
        String name = player.getName().getString();

        return switch (followMode.get()) {
            case Everyone -> true;

            case Friends -> Friends.get().isFriend(player);

            case Specific -> playerList.get().stream()
                .anyMatch(s -> s.equalsIgnoreCase(name));

            case EveryoneExceptSpecific -> playerList.get().stream()
                .noneMatch(s -> s.equalsIgnoreCase(name));
        };
    }

    private void lookAt(Vec3 target) {
        Vec3 eye = mc.player.getEyePosition();

        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;

        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0F);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, dist));

        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
    }

    private void stopKeys() {
        if (!walking) return;

        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyShift.setDown(false);

        walking = false;
    }

    @Override
    public void onDeactivate() {
        stopKeys();
        if (mc.player != null) mc.player.setDeltaMovement(Vec3.ZERO);
    }
}