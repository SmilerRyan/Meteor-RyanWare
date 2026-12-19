package smilerryan.ryanware.mixins;

import smilerryan.ryanware.modules_standard.f3_number_hider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = DebugScreenOverlay.class, priority = 1001)
public class DebugHudMixin {

    @Shadow @Final private Minecraft minecraft;

    @Inject(
        method = "extractLines",
        at = @At("HEAD")
    )
    private void ryanware_hideNumbers(
        GuiGraphicsExtractor graphics,
        List<String> text,
        boolean left,
        int width,
        CallbackInfo ci
    ) {
        if (f3_number_hider.INSTANCE == null || !f3_number_hider.INSTANCE.isActive()) return;

        for (int i = 0; i < text.size(); i++) {
            text.set(i, f3_number_hider.INSTANCE.hideCoordinateString(text.get(i)));
        }
    }
}
