package smilerryan.ryanware.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.ChatAbilities;
import net.minecraft.client.multiplayer.chat.ChatRestriction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smilerryan.ryanware.modules_standard.Settings;

@Mixin(Minecraft.class)
public abstract class MinecraftChatAbilitiesMixin {

    @Inject(method = "computeChatAbilities", at = @At("RETURN"), cancellable = true)
    private void ryanware$applyChatRestrictions(CallbackInfoReturnable<ChatAbilities> cir) {
        Settings.ChatRestrictionsMode mode = Settings.restrictionsMode();
        if (mode == Settings.ChatRestrictionsMode.UNCHANGED) return;

        if (mode == Settings.ChatRestrictionsMode.NONE) {
            cir.setReturnValue(ChatAbilities.NO_RESTRICTIONS);
            return;
        }

        ChatRestriction restriction = switch (mode) {
            case CHAT_AND_COMMANDS_DISABLED_BY_OPTIONS -> ChatRestriction.CHAT_AND_COMMANDS_DISABLED_BY_OPTIONS;
            case CHAT_DISABLED_BY_OPTIONS -> ChatRestriction.CHAT_DISABLED_BY_OPTIONS;
            case DISABLED_BY_LAUNCHER -> ChatRestriction.DISABLED_BY_LAUNCHER;
            case DISABLED_BY_PROFILE -> ChatRestriction.DISABLED_BY_PROFILE;
            default -> null;
        };

        if (restriction != null) {
            cir.setReturnValue(new ChatAbilities.Builder().addRestriction(restriction).build());
        }
    }
}
