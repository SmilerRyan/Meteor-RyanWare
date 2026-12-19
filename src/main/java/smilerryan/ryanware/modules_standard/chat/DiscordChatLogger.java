package smilerryan.ryanware.modules_standard.chat;

import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.game.SendMessageEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;

import smilerryan.ryanware.RyanWare;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class DiscordChatLogger extends Module {

    /* ================= SETTINGS ================= */

    private final Setting<String> webhook =
            settings.getDefaultGroup().add(
                    new StringSetting.Builder()
                            .name("webhook")
                            .description("Discord webhook URL.")
                            .defaultValue("")
                            .build()
            );

    private final Setting<String> usernameTemplate =
            settings.getDefaultGroup().add(
                    new StringSetting.Builder()
                            .name("username-template")
                            .description("Discord username. Variables: %player% %server%")
                            .defaultValue("%player% on %server%")
                            .build()
            );

    /* ================= THREADING ================= */

    private ExecutorService executor;
    private ScheduledExecutorService scheduler;

    private final AtomicBoolean active = new AtomicBoolean(false);

    /* ================= BUFFER ================= */

    private final StringBuilder buffer = new StringBuilder(4096);
    private volatile long lastAppendTime = 0;
    private String lastServerAddress = null;

    /* ================= MODULE ================= */

    public DiscordChatLogger() {
        super(RyanWare.CATEGORY_STANDARD, RyanWare.modulePrefix_standard + "Discord-Chat-Logger",
                "Forwards chat to Discord webhook.");
    }

    @Override
    public void onActivate() {
        executor = Executors.newSingleThreadExecutor();
        scheduler = Executors.newSingleThreadScheduledExecutor();

        active.set(true);

        scheduler.scheduleAtFixedRate(this::tryFlush, 200, 200, TimeUnit.MILLISECONDS);
        handleConnectionChange(true);
    }

    @Override
    public void onDeactivate() {
        active.set(false);

        handleConnectionChange(false);
        flush();

        if (scheduler != null) scheduler.shutdownNow();
        if (executor != null) executor.shutdownNow();
    }

    /* ================= EVENTS ================= */

    @EventHandler
    private void onSendMessage(SendMessageEvent e) {
        handleConnectionChange(true);
        append("**sent chat** " + e.message);
    }

    @EventHandler
    private void onSendPacket(PacketEvent.Send e) {
        Packet<?> p = e.packet;

        if (p instanceof ServerboundChatCommandPacket cmd) {
            handleConnectionChange(true);
            append("**sent command** /" + cmd.command());
        }

        if (p instanceof ServerboundChatCommandSignedPacket signed) {
            handleConnectionChange(true);
            append("**sent command** /" + signed.command());
        }
    }

    @EventHandler
    private void onReceiveMessage(ReceiveMessageEvent e) {
        Component t = e.getMessage();

        if (t != null) {
            handleConnectionChange(true);
            append(stripColors(t.getString()));
        }
    }

    /* ================= CORE ================= */

    private void append(String msg) {
        if (!active.get() || mc.player == null || msg == null || msg.isEmpty())
            return;

        synchronized (buffer) {
            buffer.append(msg).append("\n");
        }

        lastAppendTime = System.currentTimeMillis();
    }

    private void handleConnectionChange(boolean joinCheck) {
        try {
            ServerData current = mc.getCurrentServer();

            if (joinCheck && current != null && lastServerAddress == null) {
                lastServerAddress = current.ip;
                append("**joined server** " + lastServerAddress);
            } else if (!joinCheck && lastServerAddress != null) {
                append("**disconnected from** " + lastServerAddress);
                lastServerAddress = null;
            }
        } catch (Throwable ignored) {}
    }

    private void tryFlush() {
        if (!active.get()) return;

        if (System.currentTimeMillis() - lastAppendTime >= 1000)
            flush();
    }

    private void flush() {
        String out;

        synchronized (buffer) {
            if (buffer.length() == 0) return;

            out = buffer.toString();
            buffer.setLength(0);
        }

        sendWebhook(out);
    }

    /* ================= WEBHOOK ================= */

    private void sendWebhook(String content) {
        if (webhook.get().isEmpty()) return;

        String username = resolveUsername();

        executor.execute(() -> {
            try {
                if (content.length() <= 2000)
                    sendJsonWebhook(content, username);
                else
                    sendFileWebhook(content);

            } catch (Exception ignored) {}
        });
    }

    private void sendJsonWebhook(String content, String username) throws Exception {
        URL url = new URL(webhook.get());

        HttpURLConnection conn = (HttpURLConnection) url.openConnection();

        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setDoOutput(true);

        String payload = "{\"content\":\"" + escapeJson(content) + "\",\"username\":\"" + escapeJson(username) + "\"}";

        byte[] out = payload.getBytes(StandardCharsets.UTF_8);

        conn.setFixedLengthStreamingMode(out.length);
        conn.connect();

        try (OutputStream os = conn.getOutputStream()) {
            os.write(out);
        }

        conn.getInputStream().close();
    }

    private void sendFileWebhook(String content) throws Exception {
        String boundary = "----ChatBoundary" + System.currentTimeMillis();

        URL url = new URL(webhook.get());
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();

        conn.setRequestMethod("POST");
        conn.setDoOutput(true);

        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

        String header =
                "--" + boundary + "\r\n" +
                "Content-Disposition: form-data; name=\"file\"; filename=\"chat-log.txt\"\r\n" +
                "Content-Type: text/plain\r\n\r\n";

        String footer = "\r\n--" + boundary + "--\r\n";

        byte[] body = (header + content + footer).getBytes(StandardCharsets.UTF_8);

        conn.setFixedLengthStreamingMode(body.length);
        conn.connect();

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body);
        }

        conn.getInputStream().close();
    }

    /* ================= VARIABLES ================= */

    private String resolveUsername() {
        String player = mc.player != null ? mc.player.getName().getString() : "unknown";

        String server = "singleplayer";

        try {
            ServerData info = mc.getCurrentServer();

            if (info != null && info.ip != null && !info.ip.isEmpty())
                server = info.ip;

        } catch (Throwable ignored) {}

        return usernameTemplate.get()
                .replace("%player%", player)
                .replace("%server%", server);
    }

    /* ================= UTIL ================= */

    private String stripColors(String s) {
        if (s == null) return "";

        StringBuilder out = new StringBuilder(s.length());

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);

            if (c == '§' && i + 1 < s.length()) {
                i++;
                continue;
            }

            out.append(c);
        }

        return out.toString();
    }

    private String escapeJson(String s) {
        StringBuilder sb = new StringBuilder(s.length());

        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }

        return sb.toString();
    }
}