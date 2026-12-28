package smilerryan.ryanware.modules_standard;

import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import smilerryan.ryanware.RyanWare;

import java.util.List;

public class Settings extends Module {

    public Settings() {
        super(RyanWare.CATEGORY_STANDARD, RyanWare.modulePrefix_standard + "Settings", "Settings");
    }

    @Override
    public void onActivate() {
        toggle();
    }

    // General
    private final SettingGroup sg_General = settings.createGroup("General");

    public final Setting<String> s_Note_Command_Path = sg_General.add(new StringSetting.Builder()
        .name("Note Command Path")
        .description("The path to save notes to.")
        .defaultValue("~\\Desktop\\notes.txt")
        .build()
    );

    // AI
    private final SettingGroup sg_AI = settings.createGroup("AI");

    public enum AiProvider {
        OLLAMA("Ollama"),
        OPENAI("OpenAI"),
        LUMO_MAX_ANONYMOUS("Lumo-Max Anonymous"),
        PLAINTEXT("Plaintext");

        private final String displayName;

        AiProvider(String displayName) {
            this.displayName = displayName;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    public final Setting<AiProvider> s_AI_Provider = sg_AI.add(new EnumSetting.Builder<AiProvider>()
        .name("provider-type")
        .description("The AI provider to use: Ollama, OpenAI, Lumo-Max Anonymous or Plaintext.")
        .defaultValue(AiProvider.OLLAMA)
        .build()
    );

    public final Setting<String> s_AI_Ollama_Url = sg_AI.add(new StringSetting.Builder()
        .name("ollama-url")
        .description("Base URL of the Ollama server.")
        .defaultValue("http://localhost:11434")
        .visible(() -> s_AI_Provider.get() == AiProvider.OLLAMA)
        .build()
    );

    public final Setting<String> s_AI_Ollama_ApiKey = sg_AI.add(new StringSetting.Builder()
        .name("ollama-api-key")
        .description("Optional API key for Ollama, sent as a Bearer token. Leave empty for no key.")
        .defaultValue("")
        .visible(() -> s_AI_Provider.get() == AiProvider.OLLAMA)
        .build()
    );

    public final Setting<String> s_AI_OpenAI_Url = sg_AI.add(new StringSetting.Builder()
        .name("openai-url")
        .description("Base URL of the OpenAI-compatible server. The request goes to /v1/chat/completions below this URL.")
        .defaultValue("https://api.openai.com/v1")
        .visible(() -> s_AI_Provider.get() == AiProvider.OPENAI)
        .build()
    );

    public final Setting<String> s_AI_OpenAI_ApiKey = sg_AI.add(new StringSetting.Builder()
        .name("openai-api-key")
        .description("Optional API key for OpenAI, sent as a Bearer token. Leave empty for no key.")
        .defaultValue("")
        .visible(() -> s_AI_Provider.get() == AiProvider.OPENAI)
        .build()
    );

    public final Setting<String> s_AI_Plaintext_Url = sg_AI.add(new StringSetting.Builder()
        .name("plaintext-url")
        .description("URL of the plaintext endpoint.")
        .defaultValue("http://localhost:8080")
        .visible(() -> s_AI_Provider.get() == AiProvider.PLAINTEXT)
        .build()
    );

    public final Setting<String> s_AI_Plaintext_ApiKey = sg_AI.add(new StringSetting.Builder()
        .name("plaintext-api-key")
        .description("Optional API key for Plaintext, sent as a Bearer token. Leave empty for no key.")
        .defaultValue("")
        .visible(() -> s_AI_Provider.get() == AiProvider.PLAINTEXT)
        .build()
    );

    public final Setting<Boolean> s_WaypointHeads = sg_General.add(
        new BoolSetting.Builder()
            .name("Show player heads on locator bar")
            .description("Shows player heads on waypoint icons for player-sourced waypoints.")
            .defaultValue(true)
            .build()
    );

    public enum DragClickMode {
        DISABLED,
        WHEN_HOLDING_SHIFT,
        WHEN_NOT_HOLDING_SHIFT,
        ALWAYS
    }

    public final Setting<DragClickMode> s_DragClickMove = sg_General.add(
        new EnumSetting.Builder<DragClickMode>()
            .name("Allow drag-click to move items")
            .description("Hold left click and drag over items to move them to the other container.")
            .defaultValue(DragClickMode.WHEN_HOLDING_SHIFT)
            .build()
    );

    private static Settings instance() {
        Modules modules = Modules.get();
        if (modules == null) return null;
        return modules.get(Settings.class);
    }

    public static DragClickMode dragClickMode() {
        Settings settings = instance();
        if (settings == null) return DragClickMode.WHEN_HOLDING_SHIFT;
        return settings.s_DragClickMove.get();
    }

    public final Setting<Boolean> s_HideMeteorTranslationKeys = sg_General.add(
        new BoolSetting.Builder()
            .name("hide meteor client requests")
            .description("Treats Meteor Client translation keys and keybinds as missing, so every lookup returns the default value. This blocks server probes from detecting Meteor Client.")
            .defaultValue(true)
            .build()
    );

    public static boolean hideMeteorTranslationKeys() {
        Settings settings = instance();
        return settings != null && settings.s_HideMeteorTranslationKeys.get();
    }

    public static boolean isMeteorKey(String key) {
        return key != null && key.contains("meteor-client");
    }

    public final Setting<Boolean> s_SavedHotbarsLikeChest = sg_General.add(
        new BoolSetting.Builder()
            .name("use-saved-hotbars-like-a-chest")
            .description("Lets you drag items into the saved hotbars tab in the creative inventory, and right-click to take them out.")
            .defaultValue(true)
            .build()
    );

    public static boolean useSavedHotbarsLikeAChest() {
        Settings settings = instance();
        return settings != null && settings.s_SavedHotbarsLikeChest.get();
    }

    public final Setting<Boolean> s_SaveSavedHotbarItemsSeparately = sg_General.add(
        new BoolSetting.Builder()
            .name("Save Saved Hotbar items Seperately")
            .description("Saves each saved hotbar item in its own NBT file (1.nbt to 81.nbt) in meteor-client/ryanware/hotbar-items instead of hotbar.nbt.")
            .defaultValue(false)
            .build()
    );

    public static boolean saveSavedHotbarItemsSeparately() {
        Settings settings = instance();
        return settings != null && settings.s_SaveSavedHotbarItemsSeparately.get();
    }

    // Chat
    private final SettingGroup sg_Chat = settings.createGroup("Chat");

    public final Setting<Boolean> s_Chat_AlwaysVisible = sg_Chat.add(
        new BoolSetting.Builder()
            .name("Chat-Always-Visible")
            .description("Forces the chat to always show, instead of fading away automatically.")
            .defaultValue(true)
            .build()
    );

    public final Setting<Boolean> s_Chat_MaxWidth = sg_Chat.add(
        new BoolSetting.Builder()
            .name("Chat-Max-Width")
            .description("Forces the chat to be at maximum width all the time.")
            .defaultValue(true)
            .build()
    );

    public static boolean disableSigning() {
        Settings settings = instance();
        return settings != null && settings.s_DisableSigning.get();
    }

    public enum ChatRestrictionsMode {
        NONE,
        UNCHANGED,
        CHAT_AND_COMMANDS_DISABLED_BY_OPTIONS,
        CHAT_DISABLED_BY_OPTIONS,
        DISABLED_BY_LAUNCHER,
        DISABLED_BY_PROFILE
    }

    public final Setting<ChatRestrictionsMode> s_ChatRestrictions = sg_Chat.add(
        new EnumSetting.Builder<ChatRestrictionsMode>()
            .name("Restrictions")
            .description("The chat restrictions the game sees you as having. NONE removes all restrictions. UNCHANGED keeps the normal game value.")
            .defaultValue(ChatRestrictionsMode.NONE)
            .build()
    );

    public static ChatRestrictionsMode restrictionsMode() {
        Settings settings = instance();
        if (settings == null) return ChatRestrictionsMode.UNCHANGED;
        return settings.s_ChatRestrictions.get();
    }

    public final Setting<Boolean> s_DisableSigning = sg_Chat.add(
        new BoolSetting.Builder()
            .name("Disable-Signing")
            .description("Sends chat messages and commands without message signatures. Applies to each message when it is sent.")
            .defaultValue(true)
            .build()
    );

    // Chat Masking
    private final SettingGroup sg_ChatMasking = settings.createGroup("Chat Masking");

    public enum ChatMaskMode {
        TEXT_REPLACEMENT,
        BOX_OVERLAY
    }

    public final Setting<Boolean> s_MaskChatEnabled = sg_ChatMasking.add(
        new BoolSetting.Builder()
            .name("Enabled")
            .description("Visually masks your chat input after the prefixes.")
            .defaultValue(true)
            .build()
    );

    public final Setting<ChatMaskMode> s_MaskChatMode = sg_ChatMasking.add(
        new EnumSetting.Builder<ChatMaskMode>()
            .name("mode")
            .description("Chat masking mode.")
            .defaultValue(ChatMaskMode.BOX_OVERLAY)
            .build()
    );

    public final Setting<String> s_MaskChatSymbol = sg_ChatMasking.add(
        new StringSetting.Builder()
            .name("mask-symbol")
            .description("The symbol used to replace text.")
            .defaultValue("*")
            .visible(() -> s_MaskChatMode.get() == ChatMaskMode.TEXT_REPLACEMENT)
            .build()
    );

    public final Setting<SettingColor> s_BoxOverlayColor = sg_ChatMasking.add(
        new ColorSetting.Builder()
            .name("box-overlay-color")
            .description("Color used for Box Overlay mode.")
            .defaultValue(new SettingColor(255, 255, 255, 255))
            .visible(() -> s_MaskChatMode.get() == ChatMaskMode.BOX_OVERLAY)
            .build()
    );

    public final Setting<List<String>> s_MaskChatPrefixes = sg_ChatMasking.add(
        new StringListSetting.Builder()
            .name("prefixes")
            .description("Prefixes to obfuscate.")
            .defaultValue(List.of(
                "/l ",
                "/login ",
                "/cp ",
                "/reg ",
                "/register ",
                "/changepass ",
                "/changepassword "
            ))
            .build()
    );

    // Tab List
    private final SettingGroup sg_TabList = settings.createGroup("Tab List");

    public final Setting<Boolean> s_TabList_showPingAsNumber = sg_TabList.add(
        new BoolSetting.Builder()
            .name("show-ping-as-number")
            .description("Shows player's pings as a number instead of the bars.")
            .defaultValue(true)
            .build()
    );

    public final Setting<Boolean> s_TabList_showGamemode = sg_TabList.add(
        new BoolSetting.Builder()
            .name("show-gamemode-and-health")
            .description("Shows each player's gamemode next to their name in the tab list, and their health if available.")
            .defaultValue(true)
            .build()
    );

    public final Setting<Boolean> s_AlwaysShowPlayerHeads = sg_TabList.add(
        new BoolSetting.Builder()
            .name("always-show-player-heads")
            .description("Always shows real player heads, even on servers where they are disabled.")
            .defaultValue(true)
            .build()
    );

}