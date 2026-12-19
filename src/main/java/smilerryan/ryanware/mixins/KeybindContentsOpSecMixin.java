package smilerryan.ryanware.mixins;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.KeybindContents;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import smilerryan.ryanware.modules_standard.Settings;
import smilerryan.ryanware.utils.OpSecLog;

import java.util.function.Supplier;

@Mixin(KeybindContents.class)
public abstract class KeybindContentsOpSecMixin {

    @Shadow
    @Final
    private String name;

    @Redirect(
        method = "getNestedComponent",
        at = @At(value = "INVOKE", target = "Ljava/util/function/Supplier;get()Ljava/lang/Object;")
    )
    private Object ryanware$blockMeteorKeybind(Supplier<?> supplier) {
        if (Settings.hideMeteorTranslationKeys() && Settings.isMeteorKey(name)) {
            OpSecLog.denied("keybind lookup", name);
            return Component.literal(name);
        }
        return supplier.get();
    }
}
