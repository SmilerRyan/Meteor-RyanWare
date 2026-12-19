package smilerryan.ryanware.modules;

import meteordevelopment.orbit.EventHandler;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import smilerryan.ryanware.RyanWare;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;

import java.lang.reflect.Field;
import java.util.Map;

public class NoItemUsageCooldown extends Module {
    private Field itemUseCooldownField;
    private Field interactionManagerCooldownField;

    public NoItemUsageCooldown() {
        super(RyanWare.CATEGORY_EXTRAS, RyanWare.modulePrefix_extras + "No-Item-Usage-Cooldown", "Removes and bypasses all possible item usage cooldowns.");
        try {
            interactionManagerCooldownField = MultiPlayerGameMode.class.getDeclaredField("itemUseCooldown");
            interactionManagerCooldownField.setAccessible(true);
        } catch (Exception ignored) {}

        try {
            itemUseCooldownField = Minecraft.class.getDeclaredField("itemUseCooldown");
            itemUseCooldownField.setAccessible(true);
        } catch (Exception ignored) {}
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.gameMode == null) return;
    
        try {
            interactionManagerCooldownField.setInt(mc.gameMode, 0);
        } catch (Exception ignored) {}
    
        try {
            itemUseCooldownField.setInt(mc, 0);
        } catch (Exception ignored) {}
    
        try {
            Field cooldownsField = mc.player.getCooldowns().getClass().getDeclaredField("cooldowns");
            cooldownsField.setAccessible(true);
            Map<Item, ?> cooldowns = (Map<Item, ?>) cooldownsField.get(mc.player.getCooldowns());
            cooldowns.clear();
        } catch (Exception ignored) {}
    
        mc.player.resetOnlyAttackStrengthTicker();
    
        if (mc.player.isUsingItem()) {
            mc.player.stopUsingItem();
        }

        try {
            Field usingItemField = mc.player.getClass().getDeclaredField("usingItem");
            usingItemField.setAccessible(true);
            usingItemField.set(mc.player, false);
        
            Field itemUseTimeLeftField = mc.player.getClass().getDeclaredField("itemUseTimeLeft");
            itemUseTimeLeftField.setAccessible(true);
            itemUseTimeLeftField.setInt(mc.player, 0);
        } catch (Exception ignored) {}

    }
    
    @EventHandler
    private void onPacketSend(PacketEvent.Send event) {
        if (!(event.packet instanceof ServerboundInteractPacket)) return;
        if (mc.player == null) return;

        // Remove cooldown on main hand item after use
        ItemStack stack = mc.player.getMainHandItem();
        if (!stack.isEmpty()) {
            try {
                Field cooldownsField = mc.player.getCooldowns().getClass().getDeclaredField("cooldowns");
                cooldownsField.setAccessible(true);
                Map<Item, ?> cooldowns = (Map<Item, ?>) cooldownsField.get(mc.player.getCooldowns());
                cooldowns.remove(stack.getItem());
            } catch (Exception ignored) {}
        }
    }
}
