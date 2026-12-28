package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.combat.KillAura;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import smilerryan.ryanware.RyanWare;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;

import java.util.ArrayList;
import java.util.List;

public class Aura extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgTargeting = settings.createGroup("Targeting");
    private final SettingGroup sgCombat = settings.createGroup("Combat");

    // General
    private final Setting<Boolean> toggleOnKey = sgGeneral.add(new BoolSetting.Builder()
        .name("toggle-on-key")
        .description("Toggles the aura when the key is pressed.")
        .defaultValue(true)
        .build()
    );

    // Targeting
    private final Setting<Double> range = sgTargeting.add(new DoubleSetting.Builder()
        .name("range")
        .description("The maximum range the aura can reach.")
        .defaultValue(4.5)
        .min(0)
        .max(100)
        .build()
    );

    private final Setting<Double> stepSize = sgTargeting.add(new DoubleSetting.Builder()
        .name("step-size")
        .description("Distance to move per step when targeting.")
        .defaultValue(7)
        .min(1)
        .max(10)
        .build()
    );

    private final Setting<Boolean> players = sgTargeting.add(new BoolSetting.Builder()
        .name("players")
        .description("Target players.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> hostiles = sgTargeting.add(new BoolSetting.Builder()
        .name("hostiles")
        .description("Target hostile mobs.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> passives = sgTargeting.add(new BoolSetting.Builder()
        .name("passives")
        .description("Target passive mobs.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> throughWalls = sgTargeting.add(new BoolSetting.Builder()
        .name("through-walls")
        .description("Attack through walls.")
        .defaultValue(false)
        .build()
    );

    // Combat
    private final Setting<Integer> attacksPerTick = sgCombat.add(new IntSetting.Builder()
        .name("attacks-per-tick")
        .description("Number of attacks per tick.")
        .defaultValue(1)
        .min(1)
        .max(10)
        .build()
    );

    private Entity targetOverride = null;
    private Vec3 targetPos = null;
    private int teleportTimer = 0;
    private boolean isProcessing = false;

    public Aura() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_extras + "Aura", "Automatically attacks entities around you.");
    }

    public void onActivate() {
        targetOverride = null;
        targetPos = null;
        teleportTimer = 0;
        isProcessing = false;
    }

    public void onDeactivate() {
        targetOverride = null;
        targetPos = null;
        teleportTimer = 0;
        isProcessing = false;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        if (!isActive()) return;
        if (isProcessing) return;

        if (teleportTimer > 0) {
            teleportTimer--;
            return;
        }

        if (targetOverride != null && !targetOverride.isAlive()) {
            targetOverride = null;
            targetPos = null;
        }

        if (targetOverride == null) {
            if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY) {
                EntityHitResult hit = (EntityHitResult) mc.hitResult;
                targetOverride = hit.getEntity();
                targetPos = targetOverride.position();
            }
        }

        if (targetOverride != null) {
            if (targetPos == null) {
                targetPos = targetOverride.position();
            }
            stepTeleport();
        } else {
            List<Entity> targets = getTargets();
            if (!targets.isEmpty()) {
                targetOverride = targets.get(0);
                targetPos = targetOverride.position();
                stepTeleport();
            }
        }
    }

    private void stepTeleport() {
        if (targetPos == null || targetOverride == null) return;

        Vec3 playerPos = mc.player.position();
        double distance = Math.sqrt(
            Math.pow(targetPos.x - playerPos.x, 2) +
            Math.pow(targetPos.y - playerPos.y, 2) +
            Math.pow(targetPos.z - playerPos.z, 2)
        );

        if (distance <= range.get()) {
            // We're in range, attack the target
            attack(targetOverride);
            return;
        }

        if (distance <= stepSize.get()) {
            // Final teleport to get in range
            Vec3 finalPos = new Vec3(
                targetPos.x - (targetPos.x - playerPos.x) * (range.get() / distance),
                targetPos.y - (targetPos.y - playerPos.y) * (range.get() / distance),
                targetPos.z - (targetPos.z - playerPos.z) * (range.get() / distance)
            );
            mc.player.setPos(finalPos);
            teleportTimer = 1;
            return;
        }

        // Calculate step direction
        double dx = targetPos.x - playerPos.x;
        double dy = targetPos.y - playerPos.y;
        double dz = targetPos.z - playerPos.z;

        // Normalize and scale by step size
        double scale = stepSize.get() / distance;
        Vec3 step = new Vec3(
            playerPos.x + dx * scale,
            playerPos.y + dy * scale,
            playerPos.z + dz * scale
        );

        // Perform step teleport
        mc.player.setPos(step);
        teleportTimer = 1;
    }

    private List<Entity> getTargets() {
        List<Entity> targets = new ArrayList<>();
        Vec3 pos = mc.player.position();
        AABB box = new AABB(
            pos.x - range.get(), pos.y - range.get(), pos.z - range.get(),
            pos.x + range.get(), pos.y + range.get(), pos.z + range.get()
        );

        for (Entity entity : mc.level.getEntities((Entity) null, box)) {
            if (!(entity instanceof LivingEntity)) continue;
            if (!entity.isAlive()) continue;
            if (!throughWalls.get() && !mc.player.hasLineOfSight(entity)) continue;

            if (entity instanceof Player && players.get()) {
                targets.add(entity);
            } else if (isHostile(entity) && hostiles.get()) {
                targets.add(entity);
            } else if (isPassive(entity) && passives.get()) {
                targets.add(entity);
            }
        }

        targets.sort((a, b) -> {
            double distA = mc.player.distanceTo(a);
            double distB = mc.player.distanceTo(b);
            return Double.compare(distA, distB);
        });

        return targets;
    }

    private boolean isHostile(Entity entity) {
        return entity.getType() == EntityTypes.ZOMBIE ||
               entity.getType() == EntityTypes.SKELETON ||
               entity.getType() == EntityTypes.SPIDER ||
               entity.getType() == EntityTypes.CREEPER ||
               entity.getType() == EntityTypes.ENDERMAN ||
               entity.getType() == EntityTypes.WITCH;
    }

    private boolean isPassive(Entity entity) {
        return entity.getType() == EntityTypes.COW ||
               entity.getType() == EntityTypes.PIG ||
               entity.getType() == EntityTypes.SHEEP ||
               entity.getType() == EntityTypes.CHICKEN;
    }

    private void attack(Entity target) {
        if (mc.player == null || mc.level == null) return;
        if (target == null) return;
        if (!target.isAlive()) return;
        if (mc.player.distanceTo(target) > range.get()) return;
        if (!throughWalls.get() && !mc.player.hasLineOfSight(target)) return;

        for (int i = 0; i < attacksPerTick.get(); i++) {
            mc.gameMode.attack(mc.player, target);
            mc.player.swing(mc.player.getUsedItemHand(), mc.player.getItemInHand(mc.player.getUsedItemHand()).getInteractAnimation(), false);
        }
    }
} 