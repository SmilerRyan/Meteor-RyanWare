package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import smilerryan.ryanware.RyanWare;

public class AutoItemFrameDupe extends Module {

    private boolean tickToggle = false;

    public AutoItemFrameDupe() {
        super(
            RyanWare.CATEGORY_EXTRAS,
            RyanWare.modulePrefix_extras + "Auto-Item-Frame-Dupe",
            "Automatically interacts with item frames you look at."
        );
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {

        tickToggle = !tickToggle;
        if (!tickToggle) return;

        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (mc.hitResult == null || mc.hitResult.getType() != HitResult.Type.ENTITY) return;

        if (!(((EntityHitResult) mc.hitResult).getEntity() instanceof ItemFrame frame)) return;

        if (frame.getItem().isEmpty()) {
            mc.gameMode.interact(
                mc.player,
                frame,
                (EntityHitResult) mc.hitResult,
                InteractionHand.MAIN_HAND
            );
        } else {
            mc.gameMode.attack(mc.player, frame);
        }
    }

}