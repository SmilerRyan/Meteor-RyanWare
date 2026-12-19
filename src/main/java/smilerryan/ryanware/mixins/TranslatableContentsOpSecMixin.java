package smilerryan.ryanware.mixins;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import smilerryan.ryanware.modules_standard.Settings;
import smilerryan.ryanware.utils.OpSecLog;

@Mixin(TranslatableContents.class)
public abstract class TranslatableContentsOpSecMixin {

    @Redirect(
        method = "decompose",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/locale/Language;getOrDefault(Ljava/lang/String;)Ljava/lang/String;")
    )
    private String ryanware$blockMeteorKey(Language instance, String key) {
        if (Settings.hideMeteorTranslationKeys() && Settings.isMeteorKey(key)) {
            OpSecLog.denied("translation key lookup", key);
            return key;
        }
        return instance.getOrDefault(key);
    }

    @Redirect(
        method = "decompose",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/locale/Language;getOrDefault(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;")
    )
    private String ryanware$blockMeteorKey(Language instance, String key, String fallback) {
        if (Settings.hideMeteorTranslationKeys() && Settings.isMeteorKey(key)) {
            OpSecLog.denied("translation key lookup", key);
            return fallback;
        }
        return instance.getOrDefault(key, fallback);
    }
}
