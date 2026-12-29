package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.events.game.SendMessageEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import smilerryan.ryanware.RyanWare;

public class WinnieChat extends Module {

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

        // Uppercase everything.
        message = message.toUpperCase();

        // Replace you and u with U.
        message = message.replaceAll("(?i)(?<=\\s|^)YOU(?=\\s|$)", "U");
        message = message.replaceAll("(?i)(?<=\\s|^)U(?=\\s|$)", "U");

        // Remove all punctuation (commas, dots, question marks, and so on).
        message = message.replaceAll("\\p{P}", "").trim();

        event.message = message;
    }
}
