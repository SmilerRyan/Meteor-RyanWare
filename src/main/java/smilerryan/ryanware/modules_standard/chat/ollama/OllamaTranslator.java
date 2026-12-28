package smilerryan.ryanware.modules_standard.chat.ollama;

import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.game.SendMessageEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;
import smilerryan.ryanware.RyanWare;
import smilerryan.ryanware.modules_standard.Settings;
import net.minecraft.client.Minecraft;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class OllamaTranslator extends Module {

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgPrompt = settings.createGroup("Prompt");

    private volatile boolean sendingTranslatedChat = false;

    private static final int MAX_MESSAGES = 100;

    private final Deque<String> recentMessages = new ArrayDeque<>();

    private final Setting<String> model = sgGeneral.add(new StringSetting.Builder()
        .name("model")
        .description("Model to use.")
        .defaultValue("translategemma:latest")
        .build()
    );

    private final Setting<String> promptTemplate = sgPrompt.add(new StringSetting.Builder()
        .name("prompt-template")
        .description("Prompt template. Use {input} for your message, {username} for the current player name and {history_X} for X previous chat messages (e.g. {history_10}).")
        .defaultValue("This is a minecraft chat log\nCurrent player name: {username}\n\n{history_10}\n\nYou are a chat translator and rewriter, rewrite or transform the following message exactly as requested by the user and Return ONLY the final message content.\nMake the message kid like and loud, never add emojis or change words to be \"kid friendly\" and only ever add punctuation to tne end of its something that NEEDS to be casually just shouting YES or WTF or whatever needs nothing it needs to sound real not professional and loud\nMessage:\n{input}\n\nTranslated:\n")
        .build()
    );

    private final Setting<Boolean> queueMessages = sgGeneral.add(new BoolSetting.Builder()
        .name("queue-messages")
        .description("If enabled, messages will be sent as soon as possible instead of blocking chat whilst waiting for a response.")
        .defaultValue(true)
        .build()
    );

    private final Minecraft mc = Minecraft.getInstance();

    public OllamaTranslator() {
        super(
            RyanWare.CATEGORY_CHAT,
            RyanWare.modulePrefix_standard + "AI-Translator",
            "Sends outgoing chat messages through AI and posts the model output directly."
        );
    }

    @Override
    public void onDeactivate() {
        super.onDeactivate();
        synchronized (recentMessages) {
            recentMessages.clear();
        }
    }

    @EventHandler
    private void onReceiveMessage(ReceiveMessageEvent event) {
        if (!isActive() || event.getMessage() == null) return;

        String message = event.getMessage().getString();
        if (message == null || message.isBlank()) return;

        synchronized (recentMessages) {
            recentMessages.addLast(message);
            while (recentMessages.size() > MAX_MESSAGES) {
                recentMessages.removeFirst();
            }
        }
    }

    private String currentUsername() {
        if (mc.player != null) return mc.player.getName().getString();
        if (mc.getUser() != null) return mc.getUser().getName();
        return "";
    }

    private String buildHistoryString(String template) {
        Matcher matcher = Pattern.compile("\\{history_(\\d+)\\}").matcher(template);
        if (!matcher.find()) return "";

        int limit;
        try {
            limit = Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return "";
        }
        if (limit <= 0) return "";

        java.util.List<String> messages;
        synchronized (recentMessages) {
            messages = new java.util.ArrayList<>(recentMessages);
        }
        if (messages.isEmpty()) return "";
        if (messages.size() > limit) {
            messages = messages.subList(messages.size() - limit, messages.size());
        }
        return String.join("\n", messages);
    }

    private String buildPrompt(String input) {
        String template = promptTemplate.get();
        String history = buildHistoryString(template);
        return template
            .replaceAll("\\{history_\\d+\\}", Matcher.quoteReplacement(history))
            .replace("{username}", currentUsername())
            .replace("{input}", input);
    }

    @EventHandler
    private void onSendMessage(SendMessageEvent event) {
        if (!isActive() || event.message == null || event.message.isBlank() || sendingTranslatedChat) return;
        String fullPrompt = buildPrompt(event.message);
        if (queueMessages.get()) {
            event.cancel();
            new Thread(() -> {
                String response = Ollama.queryOllama("", model.get(), fullPrompt, this);
                sendingTranslatedChat = true;
                smilerryan.ryanware.utils.SendChat.chat(response);
                sendingTranslatedChat = false;
            }, "AI-Translator-Worker").start();
        } else {
            event.message = Ollama.queryOllama("", model.get(), fullPrompt, this);
        }
    }

}
