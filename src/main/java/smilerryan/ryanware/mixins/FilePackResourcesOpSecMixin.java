package smilerryan.ryanware.mixins;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smilerryan.ryanware.modules_standard.Settings;
import smilerryan.ryanware.utils.OpSecLog;

import java.io.InputStream;

@Mixin(FilePackResources.class)
public abstract class FilePackResourcesOpSecMixin {

    @Unique
    private static boolean ryanware$isBlockedShader(PackType type, Identifier id) {
        if (!Settings.hideMeteorTranslationKeys()) return false;
        if (type != PackType.CLIENT_RESOURCES) return false;
        if (id == null) return false;
        if (!Settings.isMeteorKey(id.getNamespace())) return false;
        if (!id.getPath().startsWith("shaders/")) return false;
        OpSecLog.denied("shader override", id.getNamespace() + ":" + id.getPath());
        return true;
    }

    @Inject(method = "getResource(Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/Identifier;)Lnet/minecraft/server/packs/resources/IoSupplier;", at = @At("HEAD"), cancellable = true)
    private void ryanware$blockShaderGet(PackType type, Identifier id, CallbackInfoReturnable<IoSupplier<InputStream>> cir) {
        if (ryanware$isBlockedShader(type, id)) cir.setReturnValue(null);
    }

    @Redirect(
        method = "listResources",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/PackResources$ResourceOutput;accept(Ljava/lang/Object;Ljava/lang/Object;)V")
    )
    private void ryanware$blockShaderList(PackResources.ResourceOutput output, Object idObj, Object supplierObj) {
        if (idObj instanceof Identifier id && ryanware$isBlockedShader(PackType.CLIENT_RESOURCES, id)) return;
        @SuppressWarnings("unchecked")
        IoSupplier<InputStream> supplier = (IoSupplier<InputStream>) supplierObj;
        output.accept((Identifier) idObj, supplier);
    }
}
