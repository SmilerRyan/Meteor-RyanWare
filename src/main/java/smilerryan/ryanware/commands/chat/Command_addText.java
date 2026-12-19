package smilerryan.ryanware.commands.chat;

import net.minecraft.client.multiplayer.ClientSuggestionProvider;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import meteordevelopment.meteorclient.commands.Command;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;

import static com.mojang.brigadier.Command.SINGLE_SUCCESS;

public class Command_addText extends Command {

    public Command_addText() {
        super(smilerryan.ryanware.RyanWare.commandPrefix + "addText", "Add any text you provide to your chat.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder
            .then(argument("text", StringArgumentType.greedyString())
                .executes(context -> {
                    Minecraft.getInstance().player.sendSystemMessage(Component.literal(StringArgumentType.getString(context, "text").replace('&', '§')));
                    return SINGLE_SUCCESS;
                })
            );
    }

}