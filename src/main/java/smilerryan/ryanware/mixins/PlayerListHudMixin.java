package smilerryan.ryanware.mixins;

import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smilerryan.ryanware.modules_standard.Settings;

@Mixin(PlayerTabOverlay.class)
public abstract class PlayerListHudMixin {

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;onlineMode()Z"))
    private boolean forceShowHeads(ClientPacketListener connection) {
        Settings settings = Modules.get().get(Settings.class);
        if (settings != null && settings.s_AlwaysShowPlayerHeads.get()) return true;
        return connection.onlineMode();
    }

    @ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I"), index = 0)
    private int modifyWidth(int width) {
        if (Modules.get().get(Settings.class).s_TabList_showPingAsNumber.get()) {
            return width + 30;
        }
        return width;
    }

    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true)
    private void onRenderLatencyIcon(GuiGraphicsExtractor graphics, int slotWidth, int xo, int yo, PlayerInfo entry, CallbackInfo ci) {
        if (!Modules.get().get(Settings.class).s_TabList_showPingAsNumber.get()) return;

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        int latency = Mth.clamp(entry.getLatency(), 0, 9999);
        int color = latency < 150 ? 0xFF00E970 :
                    latency < 300 ? 0xFFE7D020 : 0xFFD74238;
        String text = latency + "ms";
        graphics.text(font, text, xo + slotWidth - font.width(text), yo, color);
        ci.cancel();
    }
}
