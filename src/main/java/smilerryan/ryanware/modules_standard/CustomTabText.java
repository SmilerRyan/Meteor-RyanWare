package smilerryan.ryanware.modules_standard;

import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.network.chat.Component;
import smilerryan.ryanware.RyanWare;

import java.util.Collection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CustomTabText extends Module {
    private final SettingGroup sgHeader = settings.createGroup("Header Settings");
    private final SettingGroup sgFooter = settings.createGroup("Footer Settings");

    public enum HeaderMode { Remove, Replace, AddToTop, AddToEnd }
    public enum FooterMode { Remove, Replace, AddToTop, AddToEnd }

    private final Setting<Boolean> customHeaderEnabled = sgHeader.add(new BoolSetting.Builder()
        .name("custom-header").description("Enable custom header modifications.").defaultValue(true).build()
    );

    private final Setting<HeaderMode> headerMode = sgHeader.add(new EnumSetting.Builder<HeaderMode>()
        .name("header-mode").description("How to handle the server's header.").defaultValue(HeaderMode.Replace)
        .visible(customHeaderEnabled::get).build()
    );

    private final Setting<String> headerText = sgHeader.add(new StringSetting.Builder()
        .name("header-text")
        .description(
            "Custom text for the header.\n" +
            "Use & for color codes, \\n for new lines.\n" +
            "Placeholders:\n" +
            "  {players} - online player count\n" +
            "  {ping}    - your current ping"
        )
        .defaultValue("&f&l{players} Online&7&l, &c&l{ping}ms ping").visible(customHeaderEnabled::get).build()
    );

    private final Setting<Boolean> customFooterEnabled = sgFooter.add(new BoolSetting.Builder()
        .name("custom-footer").description("Enable custom footer modifications.").defaultValue(true).build()
    );

    private final Setting<FooterMode> footerMode = sgFooter.add(new EnumSetting.Builder<FooterMode>()
        .name("footer-mode").description("How to handle the server's footer.").defaultValue(FooterMode.Remove)
        .visible(customFooterEnabled::get).build()
    );

    private final Setting<String> footerText = sgFooter.add(new StringSetting.Builder()
        .name("footer-text")
        .description(
            "Custom text for the footer.\n" +
            "Use & for color codes, \\n for new lines.\n" +
            "Placeholders:\n" +
            "  {players} - online player count\n" +
            "  {ping}    - your current ping"
        )
        .defaultValue("").visible(customFooterEnabled::get).build()
    );

    private static final Pattern COLOR_PATTERN = Pattern.compile("&([0-9a-fk-or])");

    private Component serverHeader = null;
    private Component serverFooter = null;

    public CustomTabText() {
        super(RyanWare.CATEGORY_STANDARD, RyanWare.modulePrefix_standard + "Custom-Tab-Text",
            "Customize tab overlay header and footer.");
    }

    @Override
    public void onActivate() {
        serverHeader = null;
        serverFooter = null;
        forceUpdateTabText();
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event) {
        if (event.packet instanceof ClientboundTabListPacket packet) {
            serverHeader = packet.header();
            serverFooter = packet.footer();
            event.cancel();
            forceUpdateTabText();
        }
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        forceUpdateTabText();
    }

    private void forceUpdateTabText() {
        if (mc == null || mc.gui == null) return;

        PlayerTabOverlay hud = mc.gui.hud.getTabList();
        if (hud == null) return;

        if (customHeaderEnabled.get()) hud.setHeader(buildFinalText(headerText.get(), serverHeader, headerMode.get()));
        if (customFooterEnabled.get()) hud.setFooter(buildFinalText(footerText.get(), serverFooter, footerMode.get()));
    }

    private Component buildFinalText(String customText, Component serverText, Object mode) {
        String processed = replacePlaceholders(customText).replace("\\n", "\n");

        if (mode == HeaderMode.Remove || mode == FooterMode.Remove) return null;
        if (mode == HeaderMode.Replace || mode == FooterMode.Replace) return parseFormattedText(processed);
        if (mode == HeaderMode.AddToTop || mode == FooterMode.AddToTop) {
            if (serverText == null) return parseFormattedText(processed);
            return Component.empty().append(parseFormattedText(processed)).append("\n").append(serverText);
        }
        if (mode == HeaderMode.AddToEnd || mode == FooterMode.AddToEnd) {
            if (serverText == null) return parseFormattedText(processed);
            return Component.empty().append(serverText).append("\n").append(parseFormattedText(processed));
        }
        return null;
    }

    private String replacePlaceholders(String input) {
        if (input == null || input.isEmpty() || mc == null || mc.getConnection() == null) return input;

        // Online player count
        Collection<PlayerInfo> players = mc.getConnection().getOnlinePlayers();
        int playerCount = players != null ? players.size() : 0;

        // Player ping
        int ping = 0;
        if (mc.player != null) {
            PlayerInfo entry = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (entry != null) ping = entry.getLatency();
        }

        return input
            .replace("{players}", String.valueOf(playerCount))
            .replace("{ping}", String.valueOf(ping));
    }

    private Component parseFormattedText(String input) {
        if (input == null || input.isEmpty()) return Component.empty();
        Matcher matcher = COLOR_PATTERN.matcher(input);
        return Component.literal(matcher.replaceAll("§$1"));
    }
}
