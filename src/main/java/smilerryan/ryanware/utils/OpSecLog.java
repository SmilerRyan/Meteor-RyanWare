package smilerryan.ryanware.utils;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class OpSecLog {

    public static final OpSecLog INSTANCE = new OpSecLog();

    private static final Set<String> logged = ConcurrentHashMap.newKeySet();
    private static final Queue<String> pending = new ConcurrentLinkedQueue<>();

    private OpSecLog() {}

    public static void denied(String type, String name) {
        String key = type + "|" + name;
        if (!logged.add(key)) return;
        if (logged.size() > 500) logged.clear();
        pending.add("[RyanWare] Denied server " + type + ": " + name);
        flush();
    }

    public static void flush() {
        if (pending.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        mc.execute(() -> {
            if (mc.player == null) return;
            String msg;
            while ((msg = pending.poll()) != null) {
                mc.player.sendSystemMessage(Component.literal(msg));
            }
        });
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        flush();
    }
}
