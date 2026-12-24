package smilerryan.ryanware.modules_standard;

import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import smilerryan.ryanware.RyanWare;
import smilerryan.ryanware.utils.CollectedItemsStorage;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ItemCollector extends Module {
    private static final int WAIT_TICKS = 100;
    private static final double PLAYER_RANGE = 32.0;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> collectPlayerHands = sgGeneral.add(new BoolSetting.Builder()
        .name("collect-player-hands")
        .description("Also saves the main-hand and off-hand items of players within 32 blocks.")
        .defaultValue(false)
        .build()
    );

    private final Map<Integer, Integer> pendingItemIds = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerHands> lastPlayerHands = new HashMap<>();

    private static final class PlayerHands {
        private ItemStack main;
        private ItemStack off;

        private PlayerHands(ItemStack main, ItemStack off) {
            this.main = main;
            this.off = off;
        }
    }

    public ItemCollector() {
        super(
            RyanWare.CATEGORY_STANDARD,
            RyanWare.modulePrefix_standard + "Item-Collector",
            "Saves new dropped item entities as NBT files in meteor-client/ryanware/collected-items."
        );
    }

    @Override
    public void onActivate() {
        pendingItemIds.clear();
        lastPlayerHands.clear();
    }

    @Override
    public void onDeactivate() {
        pendingItemIds.clear();
        lastPlayerHands.clear();
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (!(event.packet instanceof ClientboundAddEntityPacket packet)) return;
        if (packet.getType() != EntityTypes.ITEM) return;
        pendingItemIds.putIfAbsent(packet.getId(), WAIT_TICKS);
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.level == null) return;

        collectPendingDrops();
        if (collectPlayerHands.get()) {
            collectNearbyPlayerHands();
        } else if (!lastPlayerHands.isEmpty()) {
            lastPlayerHands.clear();
        }
    }

    private void collectPendingDrops() {
        for (Integer id : pendingItemIds.keySet()) {
            Entity entity = mc.level.getEntity(id);
            if (entity instanceof ItemEntity item) {
                ItemStack stack = item.getItem();
                if (!stack.isEmpty()) {
                    CollectedItemsStorage.collect(stack, "floor");
                    pendingItemIds.remove(id);
                    continue;
                }
            }

            Integer ticksLeft = pendingItemIds.get(id);
            if (ticksLeft == null) continue;
            if (ticksLeft <= 1) {
                pendingItemIds.remove(id);
            } else {
                pendingItemIds.replace(id, ticksLeft - 1);
            }
        }
    }

    private void collectNearbyPlayerHands() {
        if (mc.player == null) return;

        double rangeSqr = PLAYER_RANGE * PLAYER_RANGE;
        Set<UUID> seen = new HashSet<>();

        for (Player player : mc.level.players()) {
            if (player == mc.player) continue;
            if (player.distanceToSqr(mc.player) > rangeSqr) continue;

            UUID id = player.getUUID();
            seen.add(id);
            String source = player.getScoreboardName();

            ItemStack main = player.getMainHandItem();
            ItemStack off = player.getOffhandItem();
            PlayerHands previous = lastPlayerHands.get(id);

            if (previous == null) {
                lastPlayerHands.put(id, new PlayerHands(main.copy(), off.copy()));
                CollectedItemsStorage.collect(main, source);
                CollectedItemsStorage.collect(off, source);
                continue;
            }

            if (!ItemStack.matches(previous.main, main)) {
                previous.main = main.copy();
                CollectedItemsStorage.collect(main, source);
            }
            if (!ItemStack.matches(previous.off, off)) {
                previous.off = off.copy();
                CollectedItemsStorage.collect(off, source);
            }
        }

        lastPlayerHands.keySet().removeIf(id -> !seen.contains(id));
    }
}
