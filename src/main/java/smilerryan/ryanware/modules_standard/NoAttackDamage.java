package smilerryan.ryanware.modules_standard;

import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.friends.Friends;
import smilerryan.ryanware.RyanWare;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;


public class NoAttackDamage extends Module {
    public enum Mode {
        Everyone,
        FriendsOnly
    }

    private final SettingGroup sg = settings.getDefaultGroup();

    private final Setting<Mode> mode = sg.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Who not to attack.")
        .defaultValue(Mode.Everyone)
        .build());
    
    private final Setting<Boolean> showInfo = sg.add(new BoolSetting.Builder()
        .name("show-info")
        .description("Show info message when blocking an attack.")
        .defaultValue(true)
        .build());

    public NoAttackDamage() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_standard + "No-Attack-Damage", "Prevents dealing damage to others.");
    }

    @EventHandler
    private void onPacketSend(PacketEvent.Send event) {
        if (!(event.packet instanceof ServerboundAttackPacket packet)) return;
        if (mc.level == null || !(mc.level.getEntity(packet.entityId()) instanceof Player player)) return;

        String playerName = player.getName().getString();

        if (mode.get() == Mode.Everyone) {
            event.cancel();
            if (showInfo.get()) info("Blocked attack on player: " + playerName);
        } else if (mode.get() == Mode.FriendsOnly) {
            if (Friends.get().isFriend(player)) {
                event.cancel();
                if (showInfo.get()) info("Blocked attack on friend: " + playerName);
            }
        }
    }
}