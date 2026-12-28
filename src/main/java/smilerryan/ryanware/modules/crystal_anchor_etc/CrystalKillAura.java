package smilerryan.ryanware.modules.crystal_anchor_etc;

import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.events.world.TickEvent;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.InteractionHand;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import smilerryan.ryanware.RyanWare;

public class CrystalKillAura extends Module {
    private final Minecraft mc = Minecraft.getInstance();

    public CrystalKillAura() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_extras + "Crystal-Kill-Aura", "Breaks end crystals as fast as possible.");
    }

    @EventHandler
    public void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;
        LocalPlayer player = mc.player;

        // fixed reach (uses player's normal reach; adjust if you add reach-detect later)
        double reach = 6.0;
        double reachSq = reach * reach;

        for (var ent : mc.level.entitiesForRendering()) {
            if (!(ent instanceof EndCrystal)) continue;
            EndCrystal crystal = (EndCrystal) ent;

            if (player.distanceToSqr(crystal) <= reachSq) {
                try { mc.gameMode.attack(player, crystal); } catch (Throwable ignored) {}
                player.swing(InteractionHand.MAIN_HAND, player.getItemInHand(InteractionHand.MAIN_HAND).getInteractAnimation(), false);
            }
        }
    }
}
