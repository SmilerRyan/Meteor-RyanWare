package smilerryan.ryanware.mixins;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.LastSeenMessagesTracker;
import net.minecraft.network.chat.LocalChatSession;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.util.Crypt;
import net.minecraft.world.entity.player.ProfileKeyPair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smilerryan.ryanware.modules_standard.Settings;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

@Mixin(ClientPacketListener.class)
public abstract class ChatSigningMixin {

    @Shadow
    private LastSeenMessagesTracker lastSeenMessages;

    @Shadow
    private LocalChatSession chatSession;

    @Shadow
    private CompletableFuture<Optional<ProfileKeyPair>> keyPairFuture;

    @Shadow
    public abstract void prepareKeyPair();

    @Unique
    private boolean ryanware$keyRequested;

    @Inject(method = "setKeyPair(Lnet/minecraft/world/entity/player/ProfileKeyPair;)V", at = @At("HEAD"), cancellable = true)
    private void ryanware$blockKeyPair(ProfileKeyPair keyPair, CallbackInfo ci) {
        if (Settings.disableSigning()) {
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void ryanware$prepareKeyWhenSigningEnabled(CallbackInfo ci) {
        if (Settings.disableSigning()) {
            ryanware$keyRequested = false;
            return;
        }

        if (chatSession == null && keyPairFuture == null && !ryanware$keyRequested) {
            ryanware$keyRequested = true;
            prepareKeyPair();
        }
    }

    @Inject(method = "sendChat", at = @At("HEAD"), cancellable = true)
    private void onSendChat(String message, CallbackInfo ci) {
        if (!Settings.disableSigning()) return;

        Instant now = Instant.now();
        long salt = Crypt.SaltSupplier.getLong();
        LastSeenMessagesTracker.Update update = lastSeenMessages.generateAndApplyUpdate();

        ((ClientPacketListener) (Object) this).send(new ServerboundChatPacket(
            message,
            now,
            salt,
            Optional.empty(),
            update.update()
        ));
        ci.cancel();
    }

    @Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
    private void onSendCommand(String command, CallbackInfo ci) {
        if (!Settings.disableSigning()) return;

        ((ClientPacketListener) (Object) this).send(new ServerboundChatCommandPacket(command));
        ci.cancel();
    }
}
