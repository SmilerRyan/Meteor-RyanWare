package smilerryan.ryanware.commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import meteordevelopment.meteorclient.commands.Command;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.chat.Component;

import static com.mojang.brigadier.Command.SINGLE_SUCCESS;

public class Command_GMC extends Command {

    public Command_GMC() {
        super(smilerryan.ryanware.RyanWare.commandPrefix + "gmc", "Toggles between Creative and Survival mode.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(context -> {
            toggleGamemode();
            return SINGLE_SUCCESS;
        });
    }

    private void toggleGamemode() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            boolean nowCreative = !mc.player.getAbilities().instabuild;

            mc.player.getAbilities().mayfly = nowCreative;
            mc.player.getAbilities().mayBuild = nowCreative;
            mc.player.getAbilities().instabuild = nowCreative;
            mc.player.getAbilities().flying = nowCreative;
            // flySpeed
            mc.player.getAbilities().invulnerable = nowCreative;
            // walkSpeed

            // Just update the client-side abilities, works for singleplayer/LAN
            mc.player.sendSystemMessage(Component.literal("§aYou are now in " + (nowCreative ? "Creative" : "Survival") + " mode!"));
        }
    }
}
