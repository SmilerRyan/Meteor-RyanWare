package smilerryan.ryanware.mixins;

import com.mojang.datafixers.DataFixer;
import net.minecraft.client.HotbarManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HotbarManager.class)
public interface HotbarManagerAccessor {
    @Accessor("fixerUpper")
    DataFixer ryanware$getFixerUpper();
}
