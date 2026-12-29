package smilerryan.ryanware.mixins;

import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smilerryan.ryanware.modules_standard.chat.ollama.OllamaSuggestions;

import java.util.Collection;

@Mixin(ClientSuggestionProvider.class)
public abstract class ClientSuggestionProviderMixin {
    @Inject(method = "getCustomTabSuggestions", at = @At("RETURN"), cancellable = true)
    private void ryanware$aiSuggestions(CallbackInfoReturnable<Collection<String>> cir) {
        Collection<String> merged = OllamaSuggestions.mergeChatSuggestions(cir.getReturnValue());
        if (merged != null) {
            cir.setReturnValue(merged);
        }
    }
}
