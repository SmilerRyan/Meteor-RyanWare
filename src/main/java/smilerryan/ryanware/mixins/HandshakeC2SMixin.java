package smilerryan.ryanware.mixins;

import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.network.protocol.handshake.ClientIntent;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;

import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import smilerryan.ryanware.modules_standard.BungeeSpoofer;

@Mixin(ClientIntentionPacket.class)
public abstract class HandshakeC2SMixin {
    @Mutable @Shadow @Final private String hostName;
    @Shadow public abstract ClientIntent intention();

    @Inject(method = "<init>(ILjava/lang/String;ILnet/minecraft/network/protocol/handshake/ClientIntent;)V",
        at = @At("RETURN"))
    private void onInit(int protocol, String host, int port, ClientIntent intent, CallbackInfo ci) {

        BungeeSpoofer mod = Modules.get().get(BungeeSpoofer.class);
        if (!mod.isActive()) return;
        if (this.intention() != ClientIntent.LOGIN) return;

        BungeeSpoofer.Personality p = mod.getSelected();
        if (p == null) return;

        this.hostName += "\u0000" + p.ip + "\u0000" + p.uuid;
    }
}
