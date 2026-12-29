package smilerryan.ryanware.modules_standard.chat.ollama;

import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.components.EditBox;

import smilerryan.ryanware.RyanWare;
import smilerryan.ryanware.mixins.ChatScreenAccessor;
import smilerryan.ryanware.modules_standard.Settings;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class OllamaSuggestions extends Module {

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgPrompt = settings.createGroup("Prompt");

    private final Setting<String> model = sgGeneral.add(new StringSetting.Builder()
        .name("model")
        .description("Model to use.")
        .defaultValue("llama3.2")
        .build()
    );

    private final Setting<Integer> debounce = sgGeneral.add(
        new IntSetting.Builder()
            .name("debounce")
            .description("Time to wait after typing before sending to AI.")
            .defaultValue(250)
            .min(0)
            .sliderMax(2000)
            .build()
    );

    private final Setting<Boolean> instantAnswers = sgGeneral.add(new BoolSetting.Builder()
        .name("instant-answers")
        .description("Trigger AI query immediately when opening chat without requiring input. Closing chat cancels slow requests.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> instantDebounce = sgGeneral.add(
        new IntSetting.Builder()
            .name("instant-debounce")
            .description("Wait time (ms) before triggering instant answer when chat opens.")
            .defaultValue(500)
            .min(0)
            .sliderMax(5000)
            .build()
    );

    private final Setting<Boolean> responseOnly = sgGeneral.add(new BoolSetting.Builder()
        .name("response-only")
        .description("Show only the AI response in chat, without the prompt or status indicators.")
        .defaultValue(false)
        .build()
    );

    public enum SuggestionDisplay {
        OVERLAY,
        CHAT_SUGGESTIONS,
        BOTH
    }

    private final Setting<SuggestionDisplay> suggestionDisplay = sgGeneral.add(
        new EnumSetting.Builder<SuggestionDisplay>()
            .name("show-where")
            .description("Where to show the AI suggestions: text overlay, real Minecraft chat suggestions (use with Tab or click), or both.")
            .defaultValue(SuggestionDisplay.BOTH)
            .build()
    );

    private final Setting<String> prompt = sgPrompt.add(new StringSetting.Builder()
        .name("prompt")
        .description("Prompt sent to AI. Use {history_X} for X previous chat messages (e.g. {history_1}, {history_100}), {username} for the current player name, {x}, {y}, {z} for your position, and {input} for the chat message. Remove the position placeholders to hide your position. Leave input empty for instant answers.")
        .defaultValue("This is a Minecraft chat log.\nCurrent player name: {username}\nCurrent position: x={x}, y={y}, z={z}\n\n{history_10}\n\nSuggest short replies the current player can send to the latest chat message.\nWrite exactly one suggestion per line. No numbers, bullets, or quotes.\nEach suggestion must be a complete message ready to send.\nIf the hint below is not empty, every suggestion must start with the hint and finish it naturally.\nHint (may be empty): {input}")
        .build()
    );

    private final Minecraft mc = Minecraft.getInstance();

    private volatile String sentPrompt = "";
    private volatile String response = "";

    private String lastInput = null;
    private String lastAppliedResponse = null;
    private String lastSuggestionResponse = null;

    /**
     * Time when the current debounce period ends.
     */
    private long debounceUntil = 0;

    /**
     * Time when instant answer debounce period ends.
     */
    private long instantDebounceUntil = 0;

    /**
     * Identifies the newest request.
     */
    private volatile int requestId = 0;

    /**
     * Actual active AI HTTP request.
     */
    private volatile Ollama.Request activeRequest = null;

    /**
     * Actual Minecraft chat messages received through Meteor.
     *
     * These are incoming game chat messages, not the chat input history.
     */
    private final Deque<String> recentMessages = new ArrayDeque<>();

    private static final int MAX_MESSAGES = 100;

    /**
     * Tracks if we've already triggered instant answer in this chat session.
     */
    private boolean instantAnswerTriggered = false;

    public OllamaSuggestions() {
        super(
            RyanWare.CATEGORY_CHAT,
            RyanWare.modulePrefix_standard + "AI-Suggestions",
            "Gets AI responses from Minecraft chat input."
        );
    }

    @Override
    public void onActivate() {
        cancelCurrentRequest();

        lastInput = null;
        sentPrompt = "";
        response = "";
        lastAppliedResponse = null;
        lastSuggestionResponse = null;
        debounceUntil = 0;
        instantDebounceUntil = 0;
        instantAnswerTriggered = false;
        requestId++;

        /*
         * Start with a fresh history for this module activation.
         */
        synchronized (recentMessages) {
            recentMessages.clear();
        }
    }

    @Override
    public void onDeactivate() {
        cancelCurrentRequest();

        lastInput = null;
        sentPrompt = "";
        response = "";
        lastAppliedResponse = null;
        lastSuggestionResponse = null;
        debounceUntil = 0;
        instantDebounceUntil = 0;
        instantAnswerTriggered = false;
        requestId++;

        synchronized (recentMessages) {
            recentMessages.clear();
        }
    }

    /**
     * Receives actual Minecraft chat messages.
     *
     * This is the same mechanism used by OllamaChat.
     *
     * It includes messages from:
     * - Other players
     * - The local player
     * - Server messages
     * - Join/leave messages
     * - Announcements
     * - Other messages received by Meteor's ReceiveMessageEvent
     */
    @EventHandler
    private void onReceiveMessage(ReceiveMessageEvent event) {
        if (!isActive()) {
            return;
        }

        if (event.getMessage() == null) {
            return;
        }

        String message = event.getMessage().getString();

        if (message == null || message.isBlank()) {
            return;
        }

        synchronized (recentMessages) {
            recentMessages.addLast(message);

            while (recentMessages.size() > MAX_MESSAGES) {
                recentMessages.removeFirst();
            }
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!isActive()) {
            return;
        }

        if (!(mc.gui.screen() instanceof ChatScreen chatScreen)) {
            // Chat closed - cancel any pending instant answer request.
            if (instantDebounceUntil > 0 || activeRequest != null) {
                cancelCurrentRequest();
                instantDebounceUntil = 0;
                instantAnswerTriggered = false;
            }

            lastInput = null;
            sentPrompt = "";
            response = "";
            lastAppliedResponse = null;
            lastSuggestionResponse = null;
            debounceUntil = 0;

            return;
        }

        EditBox field = getChatField(chatScreen);

        if (field == null) {
            return;
        }

        String input = field.getValue();

        /*
         * Instant answer handling. Only trigger when the chat input is empty.
         */
        if (instantAnswers.get() && !instantAnswerTriggered && input.isBlank()) {
            if (instantDebounceUntil == 0) {

                // Start instant answer debounce when chat opens.
                instantDebounceUntil =
                    System.currentTimeMillis() + instantDebounce.get();

            } else if (System.currentTimeMillis() >= instantDebounceUntil) {

                // Instant answer debounce finished, trigger request.
                instantAnswerTriggered = true;
                instantDebounceUntil = 0;

                int currentRequest = requestId;

                requestOllama("", currentRequest);
            }
        }

        /*
         * Refresh the real chat suggestions when the AI response changes.
         */
        if (usesChatSuggestions()) {
            if (!Objects.equals(lastSuggestionResponse, response)) {
                lastSuggestionResponse = response;
                refreshChatSuggestions(chatScreen);
            }
        } else {
            lastSuggestionResponse = null;
        }

        /*
         * Input changed - always trigger standard flow regardless
         * of instant answers.
         */
        if (!input.equals(lastInput)) {

            lastInput = input;

            /*
             * Immediately cancel the currently running HTTP request.
             */
            cancelCurrentRequest();

            /*
             * Invalidate the previous request.
             */
            requestId++;

            /*
             * Clear the old prompt/output.
             */
            sentPrompt = "";
            response = "";
            lastAppliedResponse = null;

            /*
             * Clear stale AI chat suggestions right away.
             */
            if (usesChatSuggestions()) {
                lastSuggestionResponse = "";
                refreshChatSuggestions(chatScreen);
            }

            /*
             * Stop instant answers while the user is typing, so the typed
             * hint is not overwritten by an empty-input request.
             */
            instantDebounceUntil = 0;

            /*
             * Empty input doesn't need an AI request.
             */
            if (input.isBlank()) {
                instantAnswerTriggered = false;
                debounceUntil = 0;
                return;
            }

            instantAnswerTriggered = true;

            /*
             * Start/restart debounce timer.
             */
            debounceUntil =
                System.currentTimeMillis() + debounce.get();

            return;
        }

        /*
         * Nothing changed, so check whether debounce has finished.
         */
        if (input.isBlank()) {
            return;
        }

        if (debounceUntil == 0) {
            return;
        }

        if (System.currentTimeMillis() < debounceUntil) {
            return;
        }

        /*
         * Consume the timer so this request isn't started again.
         */
        debounceUntil = 0;

        /*
         * Start the request.
         */
        int currentRequest = requestId;

        requestOllama(input, currentRequest);
    }

    /**
     * Adds AI completion words to the normal chat tab suggestions. Existing
     * suggestions (like player names) are kept.
     */
    public static Collection<String> mergeChatSuggestions(Collection<String> existing) {
        Modules modules = Modules.get();
        if (modules == null) return null;

        OllamaSuggestions module = modules.get(OllamaSuggestions.class);
        if (module == null || !module.isActive()) return null;
        if (!module.usesChatSuggestions()) return null;
        if (!(Minecraft.getInstance().gui.screen() instanceof ChatScreen chatScreen)) return null;

        List<String> lines = module.getSuggestionLines();
        if (lines.isEmpty()) return null;

        EditBox field = getChatField(chatScreen);
        if (field == null) return null;

        String value = field.getValue();
        if (value == null || value.isBlank()) return null;

        // Commands keep their normal command suggestions.
        if (value.startsWith("/")) return null;

        List<String> completions = module.buildCompletionSuffixes(value, lines);
        if (completions.isEmpty()) return null;

        Set<String> merged = new LinkedHashSet<>();

        /*
         * AI completions go first so they come before names when the game
         * sorts suggestions that match what was typed.
         */
        merged.addAll(completions);

        if (existing != null) {
            merged.addAll(existing);
        }

        return merged;
    }

    /**
     * Turns full AI messages into the text that completes the current word.
     * For example, with "im bo" typed, the AI line "im bored" gives "bored".
     */
    private List<String> buildCompletionSuffixes(String value, List<String> lines) {
        List<String> out = new ArrayList<>();

        int lastWordStart = getLastWordIndex(value);
        String prefix = value.substring(0, lastWordStart);

        String lowerValue = value.toLowerCase(Locale.ROOT);
        String lowerPrefix = prefix.toLowerCase(Locale.ROOT);

        for (String line : lines) {
            String lowerLine = line.toLowerCase(Locale.ROOT);
            String completion;

            if (!lowerValue.isEmpty() && lowerLine.startsWith(lowerValue)) {
                completion = line.substring(value.length());
            } else if (!lowerPrefix.isEmpty() && lowerLine.startsWith(lowerPrefix)) {
                completion = line.substring(prefix.length());
            } else {
                completion = line;
            }

            completion = completion.stripLeading();

            if (completion.isEmpty()) continue;
            if (completion.length() > 250) completion = completion.substring(0, 250);
            if (completion.equalsIgnoreCase(value)) continue;
            if (out.contains(completion)) continue;

            out.add(completion);

            if (out.size() >= 20) break;
        }

        return out;
    }

    private static int getLastWordIndex(String value) {
        if (value == null || value.isEmpty()) return 0;

        int lastEnd = 0;
        Matcher matcher = Pattern.compile("\\s+").matcher(value);

        while (matcher.find()) {
            lastEnd = matcher.end();
        }

        return lastEnd;
    }

    private void refreshChatSuggestions(ChatScreen chatScreen) {
        if (!(chatScreen instanceof ChatScreenAccessor accessor)) return;

        CommandSuggestions commandSuggestions = accessor.getCommandSuggestions();
        if (commandSuggestions != null) {
            commandSuggestions.updateCommandInfo();
        }
    }

    private boolean usesOverlay() {
        SuggestionDisplay display = suggestionDisplay.get();
        return display == null || display == SuggestionDisplay.OVERLAY || display == SuggestionDisplay.BOTH;
    }

    private boolean usesChatSuggestions() {
        SuggestionDisplay display = suggestionDisplay.get();
        return display == SuggestionDisplay.CHAT_SUGGESTIONS || display == SuggestionDisplay.BOTH;
    }

    /**
     * Turns the AI response into one clean suggestion per line.
     */
    private List<String> getSuggestionLines() {
        List<String> lines = new ArrayList<>();

        String text = response;
        if (text == null || text.isBlank()) return lines;
        if (text.startsWith("AI error:")) return lines;

        for (String raw : text.replace("\r\n", "\n").replace('\r', '\n').split("\n")) {
            String line = raw.trim();

            line = line.replaceFirst("^(?:[-*\u2022]+\\s+|\\d+[.)]\\s+)", "").trim();

            if (line.length() >= 2
                && ((line.startsWith("\"") && line.endsWith("\""))
                || (line.startsWith("'") && line.endsWith("'")))) {
                line = line.substring(1, line.length() - 1).trim();
            }

            if (line.isEmpty()) continue;
            if (line.length() > 250) line = line.substring(0, 250);

            lines.add(line);

            if (lines.size() >= 20) break;
        }

        return lines;
    }

    private static String formatCoord(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private String buildLocationString() {
        if (mc.player == null) return "";

        String dimension = "unknown";

        if (mc.level != null) {
            dimension = mc.level.dimension().identifier().toString();
        }

        return String.format(
            Locale.ROOT,
            "x=%.1f, y=%.1f, z=%.1f, dimension=%s",
            mc.player.getX(),
            mc.player.getY(),
            mc.player.getZ(),
            dimension
        );
    }

    /**
     * Parses the history placeholder from the prompt template
     * and extracts the requested number of messages.
     */
    private int extractHistoryCount(String promptTemplate) {
        Pattern pattern = Pattern.compile("\\{history_(\\d+)\\}");
        Matcher matcher = pattern.matcher(promptTemplate);

        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException e) {
                return 0;
            }
        }

        return 0;
    }

    /**
     * Builds the history string from actual Minecraft chat messages.
     *
     * Example:
     *
     * {history_10}
     *
     * gives the 10 most recent messages received through
     * ReceiveMessageEvent.
     */
    private String buildHistoryString(String promptTemplate) {
        int limit = extractHistoryCount(promptTemplate);

        if (limit <= 0) {
            return "";
        }

        List<String> messages;

        synchronized (recentMessages) {
            messages = new ArrayList<>(recentMessages);
        }

        if (messages.isEmpty()) {
            return "";
        }

        /*
         * Keep only the newest X messages.
         */
        if (messages.size() > limit) {
            messages = messages.subList(
                messages.size() - limit,
                messages.size()
            );
        }

        return String.join("\n", messages);
    }

    /**
     * Replaces all {history_X} placeholders in the prompt.
     */
    private String replaceHistoryPlaceholder(
        String promptTemplate,
        String history
    ) {
        return promptTemplate.replaceAll(
            "\\{history_\\d+\\}",
            Matcher.quoteReplacement(history)
        );
    }

    private void requestOllama(String input, int currentRequest) {

        /*
         * Make absolutely sure an old request isn't still active.
         */
        cancelCurrentRequest();

        String promptTemplate = prompt.get();

        String history =
            buildHistoryString(promptTemplate);

        String username = mc.player != null
            ? mc.player.getName().getString()
            : (mc.getUser() != null ? mc.getUser().getName() : "");

        String location = buildLocationString();
        String px = formatCoord(mc.player != null ? mc.player.getX() : 0);
        String py = formatCoord(mc.player != null ? mc.player.getY() : 0);
        String pz = formatCoord(mc.player != null ? mc.player.getZ() : 0);

        String fullPrompt =
            replaceHistoryPlaceholder(
                promptTemplate,
                history
            ).replace("{username}", username).replace("{input}", input)
            .replace("{x}", px)
            .replace("{y}", py)
            .replace("{z}", pz)
            .replace("{location}", location)
            .replace("{coords}", location);

        final String finalPrompt = fullPrompt;

        /*
         * Show exactly what is being sent.
         */
        sentPrompt = fullPrompt;
        response = "";

        Ollama.Request request = new Ollama.Request();

        activeRequest = request;

        Thread thread = new Thread(() -> {

            try {

                String result = Ollama.queryOllama(
                    "",
                    model.get(),
                    finalPrompt,
                    this,
                    request
                );

                /*
                 * Don't allow an obsolete request to touch the UI.
                 */
                if (
                    request.isCancelled()
                    || currentRequest != requestId
                ) {
                    return;
                }

                response =
                    result == null
                        ? ""
                        : result;

            } catch (Exception e) {

                if (
                    request.isCancelled()
                    || currentRequest != requestId
                ) {
                    return;
                }

                response =
                    "AI error: "
                    + e.getClass().getSimpleName()
                    + ": "
                    + e.getMessage();

            } finally {

                /*
                 * Only clear activeRequest if this is still
                 * the currently active request.
                 */
                if (activeRequest == request) {
                    activeRequest = null;
                }
            }

        }, "AI-Suggestions-Worker");

        thread.setDaemon(true);
        thread.start();
    }

    private void cancelCurrentRequest() {
        Ollama.Request request = activeRequest;

        if (request != null) {
            request.cancel();
            activeRequest = null;
        }
    }

    @EventHandler
    private void onRender(Render2DEvent event) {

        if (!isActive()) {
            return;
        }

        if (!(mc.gui.screen() instanceof ChatScreen)) {
            return;
        }

        if (!usesOverlay()) {
            return;
        }

        int x = 5;
        int y = 5;

        if (responseOnly.get()) {
            if (response.isEmpty()) {
                return;
            }

            for (String line : response.replace("\r\n", "\n").split("\n")) {
                event.graphics.text(mc.font, line, x, y, 0xFFFFFFFF);
                y += mc.font.lineHeight + 2;
            }

            return;
        }

        /*
         * Instant Answer Status Indicator.
         */
        if (instantAnswers.get() && !instantAnswerTriggered) {

            event.graphics.text(
                mc.font,
                "Instant: Waiting...",
                x,
                y,
                0xFFFF5555
            );

            y += mc.font.lineHeight + 4;
        }

        /*
         * PROMPT
         */
        if (!sentPrompt.isEmpty()) {

            event.graphics.text(
                mc.font,
                "Sent:",
                x,
                y,
                0xFFFFFF55
            );

            y += mc.font.lineHeight + 2;

            for (
                String line :
                sentPrompt
                    .replace("\r\n", "\n")
                    .split("\n")
            ) {

                event.graphics.text(
                    mc.font,
                    line,
                    x,
                    y,
                    0xFFFFFFFF
                );

                y += mc.font.lineHeight + 2;
            }

            y += 5;
        }

        /*
         * RESPONSE
         */
        if (!response.isEmpty()) {

            event.graphics.text(
                mc.font,
                "Response:",
                x,
                y,
                0xFF55FFFF
            );

            y += mc.font.lineHeight + 2;

            for (
                String line :
                response
                    .replace("\r\n", "\n")
                    .split("\n")
            ) {

                event.graphics.text(
                    mc.font,
                    line,
                    x,
                    y,
                    0xFFFFFFFF
                );

                y += mc.font.lineHeight + 2;
            }
        }
    }

    private static EditBox getChatField(ChatScreen chatScreen) {
        return (EditBox) chatScreen.children().stream()
            .filter(child -> child instanceof EditBox)
            .findFirst()
            .orElse(null);
    }
}