package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.game.SendMessageEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.multiplayer.PlayerInfo;
import smilerryan.ryanware.RyanWare;

import java.util.Locale;
import java.util.regex.Pattern;

public class WinnieChat extends Module {

    /*
     * Whole words that are always shown in caps.
     */
    private static final Pattern IMPORTANT_WORDS = Pattern.compile(
        "(?i)\\b(no|not|yes|yeah|never|hate|love|stop|very|always"
            + "|yo|ok|okay|sure|gg|wp|gtg|cya|bye|hi|hey|lol|lmao|omg|wtf|bro)\\b"
    );

    public WinnieChat() {
        super(
            RyanWare.CATEGORY_CHAT,
            RyanWare.modulePrefix_extras + "Winnie-Chat",
            "Turns your public chat into WINNIE chat."
        );
    }

    @EventHandler
    private void onSendMessage(SendMessageEvent event) {
        if (event.message.startsWith("/")) return;

        String message = event.message;

        /*
         * Replace you words with U and UR, in caps.
         */
        message = message.replaceAll("(?i)\\byou're\\b", "UR");
        message = message.replaceAll("(?i)\\byour\\b", "UR");
        message = message.replaceAll("(?i)\\bur\\b", "UR");
        message = message.replaceAll("(?i)\\byou\\b", "U");
        message = message.replaceAll("(?i)\\bu\\b", "U");

        /*
         * If the whole message is a player name, leave its case alone.
         */
        String trimmed = message.trim();
        boolean wholeMessageIsPlayerName = isPlayerName(trimmed);

        if (!wholeMessageIsPlayerName) {
            /*
             * Caps common important words, and keep the caps the player typed.
             */
            message = IMPORTANT_WORDS.matcher(message)
                .replaceAll(match -> match.group().toUpperCase(Locale.ROOT));

            /*
             * Short messages (1 or 2 words) are all caps.
             */
            String[] words = trimmed.isEmpty() ? new String[0] : trimmed.split("\\s+");

            if (words.length > 0 && words.length <= 2) {
                message = message.toUpperCase(Locale.ROOT);
            }
        }

        /*
         * Remove one full stop at the end, but never if the message is
         * only full stops or ends with more than one full stop.
         */
        if (message.length() > 1 && message.endsWith(".")) {
            char before = message.charAt(message.length() - 2);

            if (before != '.') {
                message = message.substring(0, message.length() - 1);
            }
        }

        event.message = message;
    }

    private boolean isPlayerName(String message) {
        if (message.isEmpty() || mc.getConnection() == null) return false;

        if (mc.player != null && message.equalsIgnoreCase(mc.player.getName().getString())) {
            return true;
        }

        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            if (info == null || info.getProfile() == null) continue;
            String name = info.getProfile().name();

            if (name != null && message.equalsIgnoreCase(name)) {
                return true;
            }
        }

        return false;
    }
}
