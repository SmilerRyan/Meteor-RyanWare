package smilerryan.ryanware.mixins;

import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smilerryan.ryanware.modules_standard.Settings;

import java.util.List;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin extends Screen {

    @Shadow
    protected EditBox input;

    @Unique
    private String ryanware$originalText;

    protected ChatScreenMixin(Component title) {
        super(title);
    }

    // STAR REPLACE MODE ONLY
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void ryanware$maskHead(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (input == null) return;

        Settings settings = Modules.get().get(Settings.class);
        if (settings == null || !settings.s_MaskChatEnabled.get()) return;

        if (settings.s_MaskChatMode.get() != Settings.ChatMaskMode.TEXT_REPLACEMENT) return;

        String text = input.getValue();
        List<String> prefixes = settings.s_MaskChatPrefixes.get();
        if (prefixes == null) return;

        String symbolStr = settings.s_MaskChatSymbol.get();
        char symbol = (symbolStr == null || symbolStr.isEmpty()) ? '*' : symbolStr.charAt(0);

        String masked = mask(text, prefixes, symbol);
        if (masked == null || masked.equals(text)) return;

        ryanware$originalText = text;

        ((TextFieldWidgetAccessor) input).setRawText(masked);
    }

    // RESTORE TEXT
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void ryanware$maskReturn(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (ryanware$originalText != null && input != null) {
            ((TextFieldWidgetAccessor) input).setRawText(ryanware$originalText);
            ryanware$originalText = null;
        }
    }

    // BOX OVERLAY
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void ryanware$boxOverlay(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (input == null) return;

        Settings settings = Modules.get().get(Settings.class);
        if (settings == null || !settings.s_MaskChatEnabled.get()) return;

        Settings.ChatMaskMode mode = settings.s_MaskChatMode.get();
        if (mode == Settings.ChatMaskMode.TEXT_REPLACEMENT) return;

        String text = input.getValue();

        List<String> prefixes = settings.s_MaskChatPrefixes.get();
        if (prefixes == null) return;

        String matchedPrefix = null;
        int prefixWidth = 0;

        for (String prefix : prefixes) {
            if (prefix != null && text.startsWith(prefix)) {
                matchedPrefix = prefix;
                prefixWidth = font.width(prefix);
                break;
            }
        }

        if (matchedPrefix == null) return;

        int x = input.getX();
        int y = input.getY();

        int textWidth = font.width(text);
        int fontHeight = font.lineHeight;

        int textY = y + (input.getHeight() - fontHeight) / 2;
        int startX = x + prefixWidth;

        int color = settings.s_BoxOverlayColor.get().getPacked();

        context.fill(
            startX,
            textY - 1,
            x + textWidth,
            textY + fontHeight + 1,
            color
        );
    }

    @Unique
    private String mask(String text, List<String> commands, char symbol) {
        if (text == null || commands == null) return null;

        for (String command : commands) {
            if (command == null) continue;

            if (text.startsWith(command)) {
                int offset = command.length();
                char[] chars = text.toCharArray();

                for (int i = offset; i < chars.length; i++) {
                    if (chars[i] != ' ') {
                        chars[i] = symbol;
                    }
                }

                return new String(chars);
            }
        }

        return null;
    }
}
