package smilerryan.ryanware.commands.chat;

import net.minecraft.client.multiplayer.ClientSuggestionProvider;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.commands.Command;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatCommandSignedPacket;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.orbit.EventHandler;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.*;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.CompletableFuture;

import static com.mojang.brigadier.Command.SINGLE_SUCCESS;

public class command_autoLogin extends Command {

    private static final File ryanwareDir = new File(MeteorClient.FOLDER, "ryanware");
    private static final File f = new File(ryanwareDir, "autologin.txt");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String RANDOM_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    public command_autoLogin() {
        super(smilerryan.ryanware.RyanWare.commandPrefix + "autoLogin", "Auto login per server + account");
    }

    private static class Entry {
        final String ip;
        final String name;
        final String password;

        Entry(String ip, String name, String password) {
            this.ip = ip;
            this.name = name;
            this.password = password;
        }

        String toLine() {
            return ip + "|" + name + "|" + password;
        }
    }

    // File format: ip|name|password, one entry per line.
    // History is kept as multiple lines for the same ip|name.
    // The LAST matching line is the current password, so the user can reorder the file freely.
    private static List<Entry> loadEntries() {
        List<Entry> list = new ArrayList<>();
        for (String line : loadRaw()) {
            String[] parts = line.split("\\|", 3);
            if (parts.length == 3 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
                list.add(new Entry(parts[0], parts[1], parts[2]));
            }
        }
        return list;
    }

    private static void saveEntries(List<Entry> entries) {
        f.getParentFile().mkdirs();
        try (BufferedWriter w = new BufferedWriter(new FileWriter(f))) {
            for (Entry e : entries) {
                w.write(e.toLine());
                w.newLine();
            }
        } catch (IOException ignored) {}
    }

    private static Entry findLast(String ip, String name) {
        Entry last = null;
        for (Entry e : loadEntries()) {
            if (e.ip.equalsIgnoreCase(ip) && e.name.equalsIgnoreCase(name)) last = e;
        }
        return last;
    }

    private static void addPassword(String ip, String name, String password) {
        List<Entry> entries = loadEntries();
        entries.add(new Entry(ip, name, password));
        saveEntries(entries);
    }

    private static void removeAll(String ip, String name) {
        List<Entry> entries = loadEntries();
        entries.removeIf(e -> e.ip.equalsIgnoreCase(ip) && e.name.equalsIgnoreCase(name));
        saveEntries(entries);
    }

    private static String randomPassword(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(RANDOM_CHARS.charAt(RANDOM.nextInt(RANDOM_CHARS.length())));
        }
        return sb.toString();
    }

    @EventHandler
    private void onMsg(ReceiveMessageEvent e) {
        String message = e.getMessage().getString().toLowerCase(Locale.ROOT);
        if (!message.contains("login")) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getCurrentServer() == null) return;

        String ip = mc.getCurrentServer().ip;
        String name = mc.getUser().getName();

        Entry entry = findLast(ip, name);
        if (entry != null && !entry.password.isEmpty()) {
            smilerryan.ryanware.utils.SendChat.command("login " + entry.password);
        }
    }

    @EventHandler
    private void onSend(PacketEvent.Send e) {
        Packet<?> packet = e.packet;
        String command = null;

        if (packet instanceof ServerboundChatCommandPacket p) command = p.command();
        else if (packet instanceof ServerboundChatCommandSignedPacket p) command = p.command();

        if (command == null) return;

        String trimmed = command.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getCurrentServer() == null) return;

        String ip = mc.getCurrentServer().ip;
        String name = mc.getUser().getName();
        Entry existing = findLast(ip, name);

        // /l <password> or /login <password>: save only when none is saved yet
        if (lower.startsWith("l ") || lower.startsWith("login ")) {
            String password = trimmed.substring(trimmed.indexOf(' ') + 1).trim();
            if (password.isEmpty()) return;
            if (existing != null && !existing.password.isEmpty()) return;

            addPassword(ip, name, password);
            info("Saved password for " + name + " at " + ip + ".");
            return;
        }

        // /register <password> or /register <password> <password>: always save the password
        if (lower.startsWith("register ")) {
            String[] args = trimmed.substring(9).trim().split("\\s+");
            if (args.length == 0 || args[0].isEmpty()) return;
            String password = args[0];
            if (password.equalsIgnoreCase(name)) return;

            addPassword(ip, name, password);
            info("Saved password for " + name + " at " + ip + ".");
            return;
        }

        // /changepassword <known_old_password> <password>: save the new password if the old one matches
        if (lower.startsWith("changepassword ")) {
            String[] args = trimmed.substring(15).trim().split("\\s+", 2);
            if (args.length < 2) return;
            String oldPassword = args[0];
            String newPassword = args[1].trim();
            if (oldPassword.isEmpty() || newPassword.isEmpty()) return;
            if (existing == null || !existing.password.equals(oldPassword)) return;

            addPassword(ip, name, newPassword);
            info("Saved password for " + name + " at " + ip + ".");
        }
    }

    private void openFile() {
        try {
            f.getParentFile().mkdirs();
            if (!f.exists()) f.createNewFile();

            String path = f.getAbsolutePath();
            String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
            ProcessBuilder pb;

            if (os.contains("win")) {
                pb = new ProcessBuilder("cmd", "/c", "start", "", path);
            } else if (os.contains("mac")) {
                pb = new ProcessBuilder("open", path);
            } else {
                pb = new ProcessBuilder("xdg-open", path);
            }

            pb.start();
        } catch (Exception e) {
            error("Failed to open file: " + e.getMessage());
        }
    }

    private CompletableFuture<Suggestions> suggestIps(SuggestionsBuilder b) {
        String remaining = b.getRemaining().toLowerCase(Locale.ROOT);
        Set<String> ips = new LinkedHashSet<>();
        for (Entry e : loadEntries()) ips.add(e.ip);
        for (String ip : ips) {
            if (ip.toLowerCase(Locale.ROOT).startsWith(remaining)) b.suggest(ip);
        }
        return b.buildFuture();
    }

    private CompletableFuture<Suggestions> suggestNames(SuggestionsBuilder b, String ip) {
        String remaining = b.getRemaining().toLowerCase(Locale.ROOT);
        Set<String> names = new LinkedHashSet<>();
        for (Entry e : loadEntries()) {
            if (e.ip.equalsIgnoreCase(ip)) names.add(e.name);
        }
        for (String name : names) {
            if (name.toLowerCase(Locale.ROOT).startsWith(remaining)) b.suggest(name);
        }
        return b.buildFuture();
    }

    private boolean requireConnection() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getCurrentServer() == null) {
            error("You must be connected to a server.");
            return false;
        }
        return true;
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> b) {
        b.then(literal("open").executes(ctx -> {
            openFile();
            return SINGLE_SUCCESS;
        }));

        b.then(literal("set")
            .then(argument("ip", StringArgumentType.string())
                .suggests((ctx, sb) -> suggestIps(sb))
                .then(argument("name", StringArgumentType.string())
                    .suggests((ctx, sb) -> suggestNames(sb, StringArgumentType.getString(ctx, "ip")))
                    .then(argument("password", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            String ip = StringArgumentType.getString(ctx, "ip");
                            String name = StringArgumentType.getString(ctx, "name");
                            String password = StringArgumentType.getString(ctx, "password");
                            addPassword(ip, name, password);
                            info("Saved password for " + name + " at " + ip + ".");
                            return SINGLE_SUCCESS;
                        })))));

        b.then(literal("setcurrent")
            .then(argument("password", StringArgumentType.greedyString())
                .executes(ctx -> {
                    if (!requireConnection()) return SINGLE_SUCCESS;
                    Minecraft mc = Minecraft.getInstance();
                    String password = StringArgumentType.getString(ctx, "password");
                    String ip = mc.getCurrentServer().ip;
                    String name = mc.getUser().getName();
                    addPassword(ip, name, password);
                    info("Saved password for " + name + " at " + ip + ".");
                    return SINGLE_SUCCESS;
                })));

        b.then(literal("register").executes(ctx -> {
            if (!requireConnection()) return SINGLE_SUCCESS;
            Minecraft mc = Minecraft.getInstance();
            String ip = mc.getCurrentServer().ip;
            String name = mc.getUser().getName();

            Entry existing = findLast(ip, name);
            if (existing != null && !existing.password.isEmpty()) {
                info("A password already exists for " + name + " at " + ip + ".");
                return SINGLE_SUCCESS;
            }

            String password = randomPassword(12);
            addPassword(ip, name, password);
            smilerryan.ryanware.utils.SendChat.command("register " + password + " " + password);
            info("Sent /register with a random password for " + name + " at " + ip + ".");
            return SINGLE_SUCCESS;
        }));

        b.then(literal("change")
            .then(argument("new", StringArgumentType.greedyString())
                .suggests((ctx, sb) -> {
                    if ("random".startsWith(sb.getRemaining().toLowerCase(Locale.ROOT))) sb.suggest("random");
                    return sb.buildFuture();
                })
                .executes(ctx -> {
                    if (!requireConnection()) return SINGLE_SUCCESS;
                    Minecraft mc = Minecraft.getInstance();
                    String ip = mc.getCurrentServer().ip;
                    String name = mc.getUser().getName();

                    Entry current = findLast(ip, name);
                    if (current == null || current.password.isEmpty()) {
                        error("No saved password for " + name + " at " + ip + ".");
                        return SINGLE_SUCCESS;
                    }

                    String arg = StringArgumentType.getString(ctx, "new").trim();
                    String newPassword = arg.equalsIgnoreCase("random") ? randomPassword(12) : arg;
                    if (newPassword.isEmpty()) {
                        error("New password is empty.");
                        return SINGLE_SUCCESS;
                    }

                    addPassword(ip, name, newPassword);
                    smilerryan.ryanware.utils.SendChat.command("changepassword " + current.password + " " + newPassword);
                    info("Sent /changepassword for " + name + " at " + ip + ".");
                    return SINGLE_SUCCESS;
                })));

        b.then(literal("copy")
            .then(argument("ip", StringArgumentType.string())
                .suggests((ctx, sb) -> suggestIps(sb))
                .then(argument("name", StringArgumentType.string())
                    .suggests((ctx, sb) -> suggestNames(sb, StringArgumentType.getString(ctx, "ip")))
                    .executes(ctx -> {
                        String ip = StringArgumentType.getString(ctx, "ip");
                        String name = StringArgumentType.getString(ctx, "name");
                        Entry e = findLast(ip, name);
                        if (e == null) {
                            error("No saved password for " + name + " at " + ip + ".");
                            return SINGLE_SUCCESS;
                        }
                        try {
                            Toolkit.getDefaultToolkit().getSystemClipboard()
                                .setContents(new StringSelection(e.password), null);
                            info("Password for " + name + " at " + ip + " copied to clipboard.");
                        } catch (Exception ex) {
                            error("Failed to copy to clipboard: " + ex.getMessage());
                        }
                        return SINGLE_SUCCESS;
                    }))));

        b.then(literal("remove")
            .then(argument("ip", StringArgumentType.string())
                .suggests((ctx, sb) -> suggestIps(sb))
                .then(argument("name", StringArgumentType.string())
                    .suggests((ctx, sb) -> suggestNames(sb, StringArgumentType.getString(ctx, "ip")))
                    .executes(ctx -> {
                        String ip = StringArgumentType.getString(ctx, "ip");
                        String name = StringArgumentType.getString(ctx, "name");
                        if (findLast(ip, name) == null) {
                            error("No saved password for " + name + " at " + ip + ".");
                            return SINGLE_SUCCESS;
                        }
                        removeAll(ip, name);
                        info("Removed all passwords for " + name + " at " + ip + ".");
                        return SINGLE_SUCCESS;
                    }))));

        b.then(literal("list").executes(ctx -> {
            List<Entry> entries = loadEntries();
            if (entries.isEmpty()) {
                info("No saved logins.");
                return SINGLE_SUCCESS;
            }

            // Latest entry per ip|name, for display counts.
            Map<String, String> latestPassword = new LinkedHashMap<>();
            for (Entry e : entries) {
                latestPassword.put(e.ip.toLowerCase(Locale.ROOT) + "|" + e.name.toLowerCase(Locale.ROOT), e.password);
            }

            Map<String, Set<String>> byServer = new LinkedHashMap<>();
            int totalAccounts = 0;
            for (Entry e : entries) {
                String key = e.ip.toLowerCase(Locale.ROOT) + "|" + e.name.toLowerCase(Locale.ROOT);
                if (!latestPassword.containsKey(key)) continue;
                latestPassword.remove(key); // count each account once, at its last position
                Set<String> names = byServer.computeIfAbsent(e.ip, k -> new LinkedHashSet<>());
                if (names.add(e.name)) totalAccounts++;
            }

            info("Saved logins (" + totalAccounts + " accounts):");
            for (Map.Entry<String, Set<String>> server : byServer.entrySet()) {
                Set<String> names = server.getValue();
                info(" - " + server.getKey() + " (" + names.size() + "): " + String.join(", ", names));
            }
            return SINGLE_SUCCESS;
        }));
    }

    public static List<String> load() {
        return loadRaw();
    }

    private static List<String> loadRaw() {
        List<String> l = new ArrayList<>();
        if (!f.exists()) return l;

        try (BufferedReader r = new BufferedReader(new FileReader(f))) {
            String s;
            while ((s = r.readLine()) != null) {
                if (!s.isBlank()) l.add(s);
            }
        } catch (IOException ignored) {}
        return l;
    }
}
