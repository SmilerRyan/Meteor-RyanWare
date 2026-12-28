package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import smilerryan.ryanware.RyanWare;

import java.lang.reflect.Constructor;

public class TotemBypass extends Module {
    private final Minecraft mc = Minecraft.getInstance();

    public TotemBypass() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_extras + "Totem-Bypass", "Tricks the server into thinking you aren't going to die.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.getConnection() == null) return;

        // Only send spoofed movement if health is low, indicating totem is likely to trigger
        if (mc.player.getHealth() <= 1.0f) {
            try {
                // Fake death state to avoid triggering the totem for other players
                fakeDeathState();
                // Continue spoofing movement to simulate "death-like" behavior
                sendFakeMovement();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private void fakeDeathState() {
        // Send a movement packet to fake being dead without triggering the totem
        double x = mc.player.getX();
        double y = mc.player.getY() - 0.05; // small downward nudge
        double z = mc.player.getZ();
        boolean onGround = mc.player.onGround();

        try {
            mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(x, y, z, onGround, mc.player.horizontalCollision));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void sendFakeMovement() throws Exception {
        double x = mc.player.getX();
        double y = mc.player.getY() - 0.05; // small downward nudge
        double z = mc.player.getZ();
        boolean onGround = mc.player.onGround();

        mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(x, y, z, onGround, mc.player.horizontalCollision));
    }
}
