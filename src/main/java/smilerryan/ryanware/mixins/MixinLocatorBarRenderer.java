package smilerryan.ryanware.mixins;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.contextualbar.LocatorBar;
import net.minecraft.client.resources.WaypointStyle;
import net.minecraft.world.entity.Entity;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.waypoints.PartialTickSupplier;
import net.minecraft.world.waypoints.TrackedWaypoint;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smilerryan.ryanware.modules_standard.Settings;

@Mixin(LocatorBar.class)
public class MixinLocatorBarRenderer {
    @Shadow @Final private Minecraft minecraft;
    @Unique private Identifier blitOverride;
    @Unique private TrackedWaypoint waypoint;

    @Inject(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", shift = At.Shift.BEFORE))
    private void injectRender(Entity entity, Level world, PartialTickSupplier tickProgress, GuiGraphicsExtractor context, int i, TrackedWaypoint trackedWaypoint, CallbackInfo ci) {
        this.waypoint = trackedWaypoint;
        this.blitOverride = null;
        if (Modules.get().get(Settings.class).s_WaypointHeads.get()) {
            var connection = Minecraft.getInstance().getConnection();
            if (connection != null && trackedWaypoint.id().left().isPresent()) {
                var info = connection.getPlayerInfo(trackedWaypoint.id().left().get());
                if (info != null) {
                    this.blitOverride = info.getSkin().body().texturePath();
                }
            }
        }
    }

    @Redirect(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V"))
    private void redirectBlit(GuiGraphicsExtractor instance, RenderPipeline renderPipeline, Identifier resourceLocation, int i, int j, int k, int l, int m) {
        if (this.blitOverride == null) {
            instance.blitSprite(renderPipeline, resourceLocation, i, j, k, l, m);
        } else {
            float distance = Mth.sqrt((float) this.waypoint.distanceSquared(this.minecraft.getCameraEntity()));
            WaypointStyle style = this.minecraft.gui.hud.getWaypointStyles().get(this.waypoint.icon().style);
            float progress = 1 - Mth.clamp((distance - style.nearDistance()) / (style.farDistance() - style.nearDistance()), 0, 1);
            k = (int) Mth.lerp(progress, 5f, Math.max(k, 5));
            l = (int) Mth.lerp(progress, 5f, Math.max(l, 5));
            instance.blit(this.blitOverride, i, j, i + k, j + l, 8f / 64, 16f / 64, 8f / 64, 16f / 64);
            instance.blit(this.blitOverride, i, j, i + k, j + l, 40f / 64, 48f / 64, 8f / 64, 16f / 64);
        }
        this.blitOverride = null;
    }
}
