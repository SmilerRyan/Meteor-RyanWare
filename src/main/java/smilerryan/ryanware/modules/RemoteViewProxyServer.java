package smilerryan.ryanware.modules;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.Style;
import net.minecraft.ChatFormatting;
import smilerryan.ryanware.RyanWare;

public class RemoteViewProxyServer extends Module {
    public static RemoteViewProxyServer INSTANCE;

    private ServerSocket serverSocket;
    private ExecutorService executor;
    private List<String> lastTabSnapshot = new ArrayList<>();
    private final List<ViewerHandler> viewers = Collections.synchronizedList(new ArrayList<>());
    public enum FormattingMode {PER_STYLE, PER_CHARACTER, STRIP}

    public RemoteViewProxyServer() {
        super(RyanWare.CATEGORY_EXTRAS, RyanWare.modulePrefix_extras + "Remote-View-Proxy", "Hosts a 1.12.2 Compatible Server on port 25565.");
    }

    private final SettingGroup sg_Logging = settings.createGroup("Logging");
    private final Setting<Boolean> s_Log_Connections = sg_Logging.add(new BoolSetting.Builder().name("log-connections").defaultValue(true).build());
    private final Setting<Boolean> s_Log_Disconnections = sg_Logging.add(new BoolSetting.Builder().name("log-disconnections").defaultValue(true).build());
    private final Setting<Boolean> s_Log_Incoming_Chat = sg_Logging.add(new BoolSetting.Builder().name("log-incoming-chat").defaultValue(true).build());
    private final Setting<Boolean> s_Log_Incoming_Commands = sg_Logging.add(new BoolSetting.Builder().name("log-incoming-commands").defaultValue(true).build());

    private final SettingGroup sg_Features = settings.createGroup("Features");
    private final Setting<Boolean> s_Features_Send_Chat_To_Viewers = sg_Features.add(new BoolSetting.Builder().name("send-chat-to-viewers").defaultValue(true).build());
    private final Setting<Boolean> s_Features_Send_Position_To_Viewers = sg_Features.add(new BoolSetting.Builder().name("send-position-to-viewers").defaultValue(true).build());
    private final Setting<Boolean> s_Features_Send_Viewer_Chat = sg_Features.add(new BoolSetting.Builder().name("send-viewer-chat").defaultValue(true).build());
    private final Setting<Boolean> s_Features_Send_Viewer_Commands = sg_Features.add(new BoolSetting.Builder().name("send-viewer-commands").defaultValue(true).build());

    private final SettingGroup sg_Strings = settings.createGroup("Strings");
    private final Setting<String> s_Strings_prefix = sg_Strings.add(new StringSetting.Builder().name("prefix").defaultValue("§4RVPS§e> ").build());
    private final Setting<String> s_Strings_chat_format = sg_Strings.add(new StringSetting.Builder().name("chat-format").defaultValue("§r<§r{name}§r> §r{msg}").build());
    private final Setting<String> s_Strings_command_format = sg_Strings.add(new StringSetting.Builder().name("command-format").defaultValue("§r<§r{name}§r> §r{msg}").build());
    private final Setting<String> s_Strings_suggestion_format = sg_Strings.add(new StringSetting.Builder().name("suggestion-format").defaultValue("§r<§r{name}§r> §r{msg}").build());
    private final Setting<String> s_Strings_name_joined_format = sg_Strings.add(new StringSetting.Builder().name("name-joined-format").defaultValue("§e{name} §ejoined the server").build());
    private final Setting<String> s_Strings_name_disconnected_format = sg_Strings.add(new StringSetting.Builder().name("name-disconnected-format").defaultValue("§e{name} §eleft the server").build());
    private final Setting<FormattingMode> s_Strings_Formatting_Mode = sg_Strings.add(new EnumSetting.Builder<FormattingMode>().name("formatting-mode").defaultValue(FormattingMode.PER_CHARACTER).build());

    private final SettingGroup sg_Features_todo = settings.createGroup("Features to Do");
    private final Setting<Boolean> s_ftd_Forward_Player_List = sg_Features_todo.add(new BoolSetting.Builder().name("forward-player-list").defaultValue(true).build());
    private final Setting<Boolean> s_ftd_Forward_Tab_Completion = sg_Features_todo.add(new BoolSetting.Builder().name("forward-tab-completion").defaultValue(true).build());
    // custom motd text (player name + server ip variables)
    // custom motd icon (file path or player skin or none)
    // custom motd playercount
    // show some of the world
    // show player when they spawn in
    // entities?

    ////////////////////////////////

    @Override
    public void onActivate() {
        viewers.clear();
        INSTANCE = this;
        executor = Executors.newCachedThreadPool();
        executor.execute(this::startServer);
    }

    @Override
    public void onDeactivate() {
        INSTANCE = null;

        List<ViewerHandler> viewersCopy;
        synchronized (viewers) {viewersCopy = new ArrayList<>(viewers);}
        for (ViewerHandler v : viewersCopy) v.kick("Server Closed");

        try {
            if (serverSocket != null) serverSocket.close();
        } catch (IOException ignored) {}

        if (executor != null) executor.shutdownNow();
    }

    private Character getLegacyCode(TextColor color) {
        if (color == null) return null;
        return switch (color.getValue()) {
            case 0x000000 -> '0';
            case 0x0000AA -> '1';
            case 0x00AA00 -> '2';
            case 0x00AAAA -> '3';
            case 0xAA0000 -> '4';
            case 0xAA00AA -> '5';
            case 0xFFAA00 -> '6';
            case 0xAAAAAA -> '7';
            case 0x555555 -> '8';
            case 0x5555FF -> '9';
            case 0x55FF55 -> 'a';
            case 0x55FFFF -> 'b';
            case 0xFF5555 -> 'c';
            case 0xFF55FF -> 'd';
            case 0xFFFF55 -> 'e';
            case 0xFFFFFF -> 'f';
            default -> null;
        };
    }


    private String toLegacyString(Component text) {
        StringBuilder out = new StringBuilder();
        FormattingMode mode = s_Strings_Formatting_Mode.get();

        text.visit((style, string) -> {

            if (mode == FormattingMode.STRIP) {
                out.append(string);
                return Optional.empty();
            }

            String prefix = "";

            TextColor color = style.getColor();
            if (color != null) {
                Character legacy = getLegacyCode(color);
                if (legacy != null) prefix += "§" + legacy;
            }

            if (style.isBold()) prefix += "§l";
            if (style.isItalic()) prefix += "§o";
            if (style.isUnderlined()) prefix += "§n";
            if (style.isStrikethrough()) prefix += "§m";
            if (style.isObfuscated()) prefix += "§k";

            if (mode == FormattingMode.PER_CHARACTER) {
                for (int i = 0; i < string.length(); i++) {
                    out.append(prefix).append(string.charAt(i));
                }
            } else {
                out.append(prefix).append(string);
            }

            return Optional.empty();
        }, Style.EMPTY);

        return out.toString();
    }

    @EventHandler
    private void onReceiveMessage(ReceiveMessageEvent e) {
        if (s_Features_Send_Chat_To_Viewers.get()) {
            broadcastChat(toLegacyString(e.getMessage()));
        }
    }

    // ---------------- SERVER ----------------

    private void startServer() {
        try {
            serverSocket = new ServerSocket(25565);

            while (!serverSocket.isClosed()) {
                Socket socket = serverSocket.accept();

                ViewerHandler handler = new ViewerHandler(socket);
                viewers.add(handler);

                executor.execute(handler);
            }
        } catch (IOException ignored) {}
    }

    private void broadcastChat(String message) {
        synchronized (viewers) {
            String json = "{\"text\":\"" + escape(message) + "\"}";

            for (ViewerHandler v : viewers) {
                v.sendChat(json);
            }
        }
    }

    private String escape(String s) {
        return s.replace("\\", "\\\\")
            .replace("\"", "\\\"");
    }


    @EventHandler
    private void onTick(TickEvent.Post event) {

        if (!s_ftd_Forward_Player_List.get()) return;
        if (mc.getConnection() == null) return;

        ClientPacketListener networkHandler = mc.getConnection();

        List<String> currentSnapshot = networkHandler.getOnlinePlayers().stream()
            .map(e -> e.getProfile().name() + " (" + e.getLatency() + "ms)")
            .collect(Collectors.toList());

        if (currentSnapshot.equals(lastTabSnapshot)) {
            return; // nothing changed
        }

        lastTabSnapshot = currentSnapshot;

        broadcastChat("Players: " + String.join(", ", currentSnapshot));
    }

    // ---------------- VIEWER ----------------

    private class ViewerHandler implements Runnable {
        private final Socket socket;

        private DataInputStream in;
        private DataOutputStream out;

        private String username;
        private volatile boolean running = true;

        private ScheduledExecutorService positionExecutor;

        ViewerHandler(Socket socket) {
            this.socket = socket;
        }

        @Override
        public void run() {
            try {
                in = new DataInputStream(socket.getInputStream());
                out = new DataOutputStream(socket.getOutputStream());

                readVarInt(in);
                int packetId = readVarInt(in);
                if (packetId != 0x00) return;

                readVarInt(in);
                readString(in);
                in.readUnsignedShort();
                int state = readVarInt(in);

                if (state == 1) {
                    handleStatus();
                    disconnect();
                    return;
                }
                if (state != 2) return;

                readVarInt(in);
                packetId = readVarInt(in);
                if (packetId != 0x00) return;

                username = readString(in);

                UUID viewerUuid = UUID.randomUUID();

                sendPacket(0x02, d -> {
                    writeString(d, viewerUuid.toString());
                    writeString(d, username);
                });

                sendPacket(0x23, d -> {
                    d.writeInt(1);
                    d.writeByte(1);
                    d.writeInt(0);
                    d.writeByte(0);
                    d.writeByte(1);
                    writeString(d, "default");
                    d.writeBoolean(false);
                });

                // sendPacket(0x2E, d -> {
                //     writeVarInt(d, 0); // Action: Add Player
                //     writeVarInt(d, 1); // Number of players
                //     d.writeLong(viewerUuid.getMostSignificantBits());
                //     d.writeLong(viewerUuid.getLeastSignificantBits());
                //     writeString(d, username);
                //     writeVarInt(d, 0); // Number of properties
                //     writeVarInt(d, 3); // Gamemode: Creative
                //     writeVarInt(d, 0); // Ping
                //     d.writeBoolean(false); // Has display name
                // });

                Minecraft client = Minecraft.getInstance();
                double initialX = (client != null && client.player != null) ? client.player.getX() : 0;
                double initialY = (client != null && client.player != null) ? client.player.getY() : 0;
                double initialZ = (client != null && client.player != null) ? client.player.getZ() : 0;
                float initialYaw = (client != null && client.player != null) ? client.player.getYRot() : 0;
                float initialPitch = (client != null && client.player != null) ? client.player.getXRot() : 0;

                sendPacket(0x2F, d -> {
                    if(s_Features_Send_Position_To_Viewers.get()) {
                        d.writeDouble(initialX);
                        d.writeDouble(initialY);
                        d.writeDouble(initialZ);
                        d.writeFloat(initialYaw);
                        d.writeFloat(initialPitch);
                    } else {
                        d.writeDouble(0);
                        d.writeDouble(0);
                        d.writeDouble(0);
                        d.writeFloat(0);
                        d.writeFloat(0);
                    }  
                    d.writeByte(0); // Flags
                    writeVarInt(d, 999); // Teleport ID
                });

                if (s_Log_Connections.get()) log(s_Strings_name_joined_format.get().replace("{name}",username));

                startPositionSync();

                while (running) {
                    try {
                        int length = readVarInt(in);
                        byte[] data = new byte[length];
                        in.readFully(data);

                        DataInputStream pin =
                                new DataInputStream(new ByteArrayInputStream(data));

                        int id = readVarInt(pin);

                        if (id == 0x0B) {
                            long keepAlive = pin.readLong();
                            sendPacket(0x0B, d -> d.writeLong(keepAlive));
                        }
                        else if (id == 0x02) {
                            String msg = readString(pin);
                            if (msg.startsWith("/")) {
                                if (s_Log_Incoming_Commands.get())
                                    log(s_Strings_command_format.get().replace("{name}",username).replace("{msg}",msg));
                                if (s_Features_Send_Viewer_Commands.get()) {
                                    Minecraft.getInstance().execute(() -> {
                                        if (mc.player != null && mc.player.connection != null) {
                                            smilerryan.ryanware.utils.SendChat.command(msg.substring(1));
                                        }
                                    });
                                }

                            } else {
                                if (s_Log_Incoming_Chat.get())
                                    log(s_Strings_chat_format.get().replace("{name}",username).replace("{msg}",msg));

                                if (s_Features_Send_Viewer_Chat.get()) {
                                    Minecraft.getInstance().execute(() -> {
                                        if (mc.player != null && mc.player.connection != null) {
                                            smilerryan.ryanware.utils.SendChat.chat(msg);
                                        }
                                    });
                                }
                            }
                        }

                        else if (id == 0x01 && s_ftd_Forward_Tab_Completion.get()) {
                            String msg = readString(pin);
                            log(s_Strings_suggestion_format.get().replace("{name}",username).replace("{msg}",msg));
                        }

                    } catch (Exception e) {
                        break;
                    }
                }

            } catch (Exception ignored) {
            } finally {
                disconnect();
            }
        }

        public void kick(String reason) {
            try {
                sendPacket(0x1A, d -> writeString(d, "{\"text\":\"" + escape(reason) + "\"}"));
            } catch (IOException ignored) {}
            disconnect();
        }

        public void sendChat(String json) {
            try {
                sendPacket(0x0F, d -> {
                    writeString(d, json);
                    d.writeByte(0);
                });
            } catch (IOException ignored) {}
        }

        private void startPositionSync() {
            positionExecutor = Executors.newSingleThreadScheduledExecutor();

            positionExecutor.scheduleAtFixedRate(() -> {
                if (!running) return;

                try {
                    Minecraft client = Minecraft.getInstance();
                    if (client == null || client.player == null) return;

                    sendPacket(0x2F, d -> {
                        if(s_Features_Send_Position_To_Viewers.get()) {
                            d.writeDouble(client.player.getX());
                            d.writeDouble(client.player.getY());
                            d.writeDouble(client.player.getZ());
                            d.writeFloat(client.player.getYRot());
                            d.writeFloat(client.player.getXRot());
                        } else {
                            d.writeDouble(0);
                            d.writeDouble(0);
                            d.writeDouble(0);
                            d.writeFloat(0);
                            d.writeFloat(0);
                        }                        
                        d.writeByte(0);
                        writeVarInt(d, 999);
                    });

                } catch (Exception e) {
                    disconnect();
                }

            }, 0, 50, TimeUnit.MILLISECONDS);
        }

        private void handleStatus() throws IOException {
            readVarInt(in);
            int id = readVarInt(in);
            if (id != 0x00) return;

            String json =
                    "{\"version\":{\"name\":\"1.12.2\",\"protocol\":340}," +
                    "\"players\":{\"max\":100,\"online\":0,\"sample\":[]}," +
                    "\"description\":{\"text\":\"Remote View Server\"}}";

            sendPacket(0x00, d -> writeString(d, json));

            readVarInt(in);
            readVarInt(in);
            long ping = in.readLong();

            sendPacket(0x01, d -> d.writeLong(ping));
        }

        private synchronized void sendPacket(int id, PacketWriter writer) throws IOException {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            DataOutputStream d = new DataOutputStream(buf);

            writeVarInt(d, id);
            writer.write(d);

            byte[] data = buf.toByteArray();

            writeVarInt(out, data.length);
            out.write(data);
            out.flush();
        }

        public void disconnect() {
            if (!running) return;
            running = false;

            try { socket.close(); } catch (IOException ignored) {}

            if (positionExecutor != null) {
                positionExecutor.shutdownNow();
                positionExecutor = null;
            }

            viewers.remove(this);

            if (username != null && s_Log_Disconnections.get()) {
                log(s_Strings_name_disconnected_format.get().replace("{name}",username));
            }
        }
    }

    private interface PacketWriter {
        void write(DataOutputStream d) throws IOException;
    }

    private int readVarInt(DataInputStream in) throws IOException {
        int value = 0;
        int pos = 0;
        byte b;

        do {
            b = in.readByte();
            value |= (b & 0x7F) << pos;
            pos += 7;
            if (pos > 35) throw new IOException("VarInt too big");
        } while ((b & 0x80) != 0);

        return value;
    }

    private void writeVarInt(DataOutputStream out, int value) throws IOException {
        while ((value & 0xFFFFFF80) != 0) {
            out.writeByte((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.writeByte(value);
    }

    private String readString(DataInputStream in) throws IOException {
        int len = readVarInt(in);
        byte[] b = new byte[len];
        in.readFully(b);
        return new String(b, "UTF-8");
    }

    private void writeString(DataOutputStream out, String s) throws IOException {
        byte[] b = s.getBytes("UTF-8");
        writeVarInt(out, b.length);
        out.write(b);
    }

    private void log(String m) {
        String msg = s_Strings_prefix.get() + m;

        Minecraft client = Minecraft.getInstance();
        if (client == null) return;

        client.execute(() -> {
            if (client.player != null) {
                client.player.sendSystemMessage(Component.literal(msg));
            }
        });
    }
}
