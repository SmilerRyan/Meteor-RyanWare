package smilerryan.ryanware.modules_standard;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import smilerryan.ryanware.RyanWare;

public class PlayerTracers extends Module {

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<SettingColor> tracerColor = sgGeneral.add(new ColorSetting.Builder()
        .name("color")
        .description("Tracer color.")
        .defaultValue(new SettingColor(255, 0, 0, 255))
        .build()
    );

    private final Setting<Boolean> ignore0Ping = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-0-ping")
        .description("Ignore players with 0ms ping.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> ignoreBotTag = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-bot-tag")
        .description("Ignore players containing [BOT].")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> ignoreNpcTag = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-npc-tag")
        .description("Ignore players containing [NPC].")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> ignoreCIT = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-cit")
        .description("Ignore CIT fake players.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> ignoreInvisible = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-invisible")
        .description("Ignore invisible players.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> ignoreSpectators = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-spectators")
        .description("Ignore spectators.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> ignoreNoTabEntry = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-no-tab-entry")
        .description("Ignore players missing from tab list.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> ignoreBadUUID = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-bad-uuid")
        .description("Ignore non UUID v4 players.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> ignoreOutOfSight = sgGeneral.add(new BoolSetting.Builder()
        .name("ignore-out-of-sight")
        .description("Ignore players with no visible body part.")
        .defaultValue(false)
        .build()
    );

    public PlayerTracers() {
        super(
            RyanWare.CATEGORY_STANDARD,
            RyanWare.modulePrefix_standard + "Player-Tracers",
            "Draws stable tracers to real players."
        );
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.player == null || mc.level == null) return;

        float t = event.tickDelta;

        // Interpolated eye position
        double px = lerp(mc.player.xo, mc.player.getX(), t);
        double py = lerp(mc.player.yo, mc.player.getY(), t)
                + mc.player.getEyeHeight(mc.player.getPose());
        double pz = lerp(mc.player.zo, mc.player.getZ(), t);

        // Small forward offset keeps start point inside frustum
        Vec3 forward = mc.player.getViewVector(t).scale(0.25);
        double sx = px + forward.x;
        double sy = py + forward.y;
        double sz = pz + forward.z;

        for (Player player : mc.level.players()) {

            if (player == mc.player)
                continue;

            PlayerInfo entry = mc.getConnection()
                .getPlayerInfo(player.getUUID());

            if (ignoreNoTabEntry.get() && entry == null)
                continue;

            if (ignore0Ping.get() && entry != null && entry.getLatency() <= 0)
                continue;

            if (ignoreInvisible.get() && player.isInvisible())
                continue;

            if (ignoreSpectators.get() && player.isSpectator())
                continue;

            if (ignoreBadUUID.get() && player.getUUID().version() != 4)
                continue;


            String name = stripFormatting(player.getName().getString());
            String display = stripFormatting(player.getDisplayName().getString());


            if (ignoreBotTag.get()
                    && (name.contains("[BOT]")
                    || display.contains("[BOT]")))
                continue;


            if (ignoreNpcTag.get()
                    && (name.contains("[NPC]")
                    || display.contains("[NPC]")))
                continue;


            if (ignoreCIT.get()
                    && (name.startsWith("CIT-")
                    || display.startsWith("CIT-")))
                continue;

            if (ignoreOutOfSight.get() && !isPlayerVisible(player))
                continue;

            double tx = lerp(player.xo, player.getX(), t);
            double ty = lerp(player.yo, player.getY(), t)
                    + player.getEyeHeight(player.getPose());
            double tz = lerp(player.zo, player.getZ(), t);

            event.renderer.line(sx, sy, sz, tx, ty, tz, tracerColor.get());
        }
    }

    private boolean isPlayerVisible(Player target) {
        AABB box = target.getBoundingBox();
        Vec3 start = mc.player.getEyePosition();

        for (int x = 0; x <= 2; x++) {
            for (int y = 0; y <= 3; y++) {
                for (int z = 0; z <= 2; z++) {
                    Vec3 end = new Vec3(
                        box.minX + box.getXsize() * x / 2.0,
                        box.minY + box.getYsize() * y / 3.0,
                        box.minZ + box.getZsize() * z / 2.0
                    );

                    if (mc.level.clip(new net.minecraft.world.level.ClipContext(
                        start, end,
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE,
                        mc.player
                    )).getType() == net.minecraft.world.phys.HitResult.Type.MISS)
                        return true;
                }
            }
        }
        return false; // No collisions found
    }

    private double lerp(double a, double b, float t) {
        return a + (b - a) * t;
    }

    private String stripFormatting(String s) {
        if (s == null || s.isEmpty()) return "";

        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§') { i++; continue; }
            out.append(c);
        }
        return out.toString().trim();
    }
}
