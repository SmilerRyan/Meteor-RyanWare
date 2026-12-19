package smilerryan.ryanware.mixins;

import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smilerryan.ryanware.modules_standard.Settings;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

@Mixin(ChatComponent.class)
public class ChatHudMixin {

    private int lastWidth = -1;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void onInit(CallbackInfo ci) {
        try {
            Settings settings = Modules.get().get(Settings.class);
            if (settings == null || !settings.s_Chat_MaxWidth.get()) return;
            Class<?> clazz = ChatComponent.class;
            for (Field f : clazz.getDeclaredFields()) {
                try {
                    Class<?> t = f.getType();
                    if (List.class.isAssignableFrom(t)) {
                        f.setAccessible(true);
                        Object cur = f.get(this);
                        if (cur instanceof List) {
                            @SuppressWarnings("unchecked")
                            List<Object> curList = (List<Object>) cur;
                            ArrayList<Object> newList = new ArrayList<>(curList);
                            f.set(this, newList);
                        }
                    }
                } catch (Throwable inner) {}
            }
        } catch (Throwable t) {}
    }

    @Inject(method = "getWidth", at = @At("RETURN"), cancellable = true)
    private void onGetWidth(CallbackInfoReturnable<Integer> cir) {
        try {
            Settings settings = Modules.get().get(Settings.class);
            if (settings == null || !settings.s_Chat_MaxWidth.get()) return;
            cir.setReturnValue(Minecraft.getInstance().getWindow().getGuiScaledWidth() - 10);
            Minecraft.getInstance().options.chatWidth().set(1.0);
        } catch (Throwable ignored) {}
    }

}
