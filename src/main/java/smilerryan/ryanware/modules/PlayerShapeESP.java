package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import smilerryan.ryanware.RyanWare;

import java.util.ArrayList;
import java.util.List;

public class PlayerShapeESP extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgColors = settings.createGroup("Colors");

    private final Setting<Boolean> onlyOwn = sgGeneral.add(new BoolSetting.Builder()
        .name("only-own")
        .description("Only render shapes for your own player.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Double> ballSize = sgGeneral.add(new DoubleSetting.Builder()
        .name("sphere-size")
        .description("Size of the spheres.")
        .defaultValue(0.1)
        .min(0.1)
        .max(0.5)
        .sliderMax(0.5)
        .build()
    );

    private final Setting<Double> shapeSize = sgGeneral.add(new DoubleSetting.Builder()
        .name("shape-size")
        .description("Size of the main shape.")
        .defaultValue(1.5)
        .min(0.1)
        .max(3.0)
        .sliderMax(3.0)
        .build()
    );

    private final Setting<Double> friendSize = sgGeneral.add(new DoubleSetting.Builder()
        .name("friend-size")
        .description("Size for friends.")
        .defaultValue(1.5)
        .min(0.1)
        .max(3.0)
        .sliderMax(3.0)
        .build()
    );

    private final Setting<Double> enemySize = sgGeneral.add(new DoubleSetting.Builder()
        .name("enemy-size")
        .description("Size for enemies.")
        .defaultValue(0.5)
        .min(0.1)
        .max(3.0)
        .sliderMax(3.0)
        .build()
    );

    private final Setting<Integer> gradation = sgGeneral.add(new IntSetting.Builder()
        .name("gradation")
        .description("Detail level of the shapes.")
        .defaultValue(30)
        .min(20)
        .max(100)
        .sliderMax(100)
        .build()
    );

    private final Setting<SettingColor> shapeColor = sgColors.add(new ColorSetting.Builder()
        .name("shape-color")
        .description("Color of the main shape.")
        .defaultValue(new SettingColor(231, 180, 122, 255))
        .build()
    );

    private final Setting<SettingColor> headColor = sgColors.add(new ColorSetting.Builder()
        .name("head-color")
        .description("Color of the head sphere.")
        .defaultValue(new SettingColor(240, 50, 180, 255))
        .build()
    );

    public PlayerShapeESP() {
        super(RyanWare.CATEGORY_VISUALS, RyanWare.modulePrefix_extras + "Player-Shape-ESP", "Renders 3D shapes around players.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        for (Player player : mc.level.players()) {
            if (onlyOwn.get() && player != mc.player) continue;

            double size = getPlayerSize(player);
            Vec3 base = getEntityPosition(player, event.tickDelta);
            Vec3 forward = base.add(0.0, player.getBbHeight() / 2.4, 0.0)
                .add(Vec3.directionFromRotation(0.0f, player.getYRot()).scale(0.1));
            Vec3 left = forward.add(Vec3.directionFromRotation(0.0f, player.getYRot() - 90.0f).scale(ballSize.get()));
            Vec3 right = forward.add(Vec3.directionFromRotation(0.0f, player.getYRot() + 90.0f).scale(ballSize.get()));

            // Draw spheres
            drawSphere(player, ballSize.get(), gradation.get(), left, shapeColor.get(), 0, event.tickDelta, event);
            drawSphere(player, ballSize.get(), gradation.get(), right, shapeColor.get(), 0, event.tickDelta, event);
            
            // Draw main shape
            drawMainShape(player, size, forward, event.tickDelta, event);
        }
    }

    private double getPlayerSize(Player player) {
        if (Friends.get().isFriend(player)) {
            return friendSize.get();
        } else if (player != mc.player) {
            return enemySize.get();
        } else {
            return shapeSize.get();
        }
    }

    private Vec3 getEntityPosition(Entity entity, float tickDelta) {
        double x = entity.xo + (entity.getX() - entity.xo) * tickDelta;
        double y = entity.yo + (entity.getY() - entity.yo) * tickDelta;
        double z = entity.zo + (entity.getZ() - entity.zo) * tickDelta;
        return new Vec3(x, y, z);
    }

    private void drawSphere(Player player, double radius, int gradation, Vec3 pos, SettingColor color, int stage, float tickDelta, Render3DEvent event) {
        for (float alpha = 0.0f; alpha < Math.PI; alpha += Math.PI / gradation) {
            for (float beta = 0.0f; beta < 2 * Math.PI; beta += Math.PI / gradation) {
                double x1 = pos.x + radius * Math.cos(beta) * Math.sin(alpha);
                double y1 = pos.y + radius * Math.sin(beta) * Math.sin(alpha);
                double z1 = pos.z + radius * Math.cos(alpha);

                double sin = Math.sin(alpha + Math.PI / gradation);
                double x2 = pos.x + radius * Math.cos(beta) * sin;
                double y2 = pos.y + radius * Math.sin(beta) * sin;
                double z2 = pos.z + radius * Math.cos(alpha + Math.PI / gradation);

                Vec3 base = getEntityPosition(player, tickDelta);
                Vec3 forward = base.add(0.0, player.getBbHeight() / 2.4, 0.0)
                    .add(Vec3.directionFromRotation(0.0f, player.getYRot()).scale(0.1));
                Vec3 vec3d = new Vec3(x1, y1, z1);

                switch (stage) {
                    case 1:
                        if (!vec3d.closerThan(forward, 0.145)) continue;
                        break;
                    case 2:
                        double size = getPlayerSize(player);
                        if (vec3d.closerThan(forward, size + 0.095)) continue;
                        break;
                }

                event.renderer.line(x1, y1, z1, x2, y2, z2, color);
            }
        }
    }

    private void drawMainShape(Player player, double size, Vec3 start, float tickDelta, Render3DEvent event) {
        Vec3 copy = start;
        start = start.add(Vec3.directionFromRotation(0.0f, player.getYRot()).scale(0.1));
        Vec3 end = start.add(Vec3.directionFromRotation(0.0f, player.getYRot()).scale(size));
        
        List<Vec3> vecs = getVec3ds(start, 0.1);
        for (Vec3 vec3d : vecs) {
            if (vec3d.closerThan(copy, 0.145)) {
                if (!vec3d.closerThan(copy, 0.135)) {
                    Vec3 pos = vec3d.add(Vec3.directionFromRotation(0.0f, player.getYRot()).scale(size));
                    event.renderer.line(vec3d.x, vec3d.y, vec3d.z, pos.x, pos.y, pos.z, shapeColor.get());
                }
            }
        }

        drawSphere(player, 0.1, gradation.get(), start, shapeColor.get(), 1, tickDelta, event);
        drawSphere(player, 0.1, gradation.get(), end, headColor.get(), 2, tickDelta, event);
    }

    private List<Vec3> getVec3ds(Vec3 vec3d, double radius) {
        List<Vec3> vec3ds = new ArrayList<>();
        
        for (float alpha = 0.0f; alpha < Math.PI; alpha += Math.PI / gradation.get()) {
            for (float beta = 0.0f; beta < 2 * Math.PI; beta += Math.PI / gradation.get()) {
                double x1 = vec3d.x + radius * Math.cos(beta) * Math.sin(alpha);
                double y1 = vec3d.y + radius * Math.sin(beta) * Math.sin(alpha);
                double z1 = vec3d.z + radius * Math.cos(alpha);
                Vec3 vec = new Vec3(x1, y1, z1);
                vec3ds.add(vec);
            }
        }
        
        return vec3ds;
    }
}