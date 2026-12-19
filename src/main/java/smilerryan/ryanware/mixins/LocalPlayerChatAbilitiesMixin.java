package smilerryan.ryanware.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.ChatAbilities;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerChatAbilitiesMixin {

    @Inject(method = "chatAbilities", at = @At("HEAD"), cancellable = true)
    private void ryanware$recomputeChatAbilities(CallbackInfoReturnable<ChatAbilities> cir) {
        cir.setReturnValue(Minecraft.getInstance().computeChatAbilities());
    }
}
