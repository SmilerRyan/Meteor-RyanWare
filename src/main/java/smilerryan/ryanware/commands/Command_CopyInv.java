package smilerryan.ryanware.commands;

import net.minecraft.client.multiplayer.ClientSuggestionProvider;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import meteordevelopment.meteorclient.commands.Command;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.resources.RegistryOps;
import net.minecraft.network.chat.Component;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;

import static com.mojang.brigadier.Command.SINGLE_SUCCESS;

public class Command_CopyInv extends Command {

    private static final File DIR = new File("meteor-client/ryanware/copyInv");

    public Command_CopyInv() {
        super(
            smilerryan.ryanware.RyanWare.commandPrefix + "copyInv",
            "Save/load/delete inventory snapshots."
        );
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {

        builder.then(literal("save")
            .then(argument("name", StringArgumentType.word())
                .suggests((ctx, b) -> suggestFiles(b))
                .executes(ctx -> {
                    save(StringArgumentType.getString(ctx, "name"));
                    return SINGLE_SUCCESS;
                })));

        builder.then(literal("load")
            .then(argument("name", StringArgumentType.word())
                .suggests((ctx, b) -> suggestFiles(b))
                .executes(ctx -> {
                    load(StringArgumentType.getString(ctx, "name"));
                    return SINGLE_SUCCESS;
                })));

        builder.then(literal("delete")
            .then(argument("name", StringArgumentType.word())
                .suggests((ctx, b) -> suggestFiles(b))
                .executes(ctx -> {
                    delete(StringArgumentType.getString(ctx, "name"));
                    return SINGLE_SUCCESS;
                })));
    }


    private CompletableFuture<Suggestions> suggestFiles(SuggestionsBuilder builder) {

        DIR.mkdirs();

        File[] files = DIR.listFiles((dir, name) -> name.endsWith(".nbt"));

        if (files != null) {
            for (File file : files) {
                String n = file.getName();
                builder.suggest(n.substring(0, n.length() - 4));
            }
        }

        return builder.buildFuture();
    }


    private void save(String name) {

        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null) return;

        DIR.mkdirs();

        File file = new File(DIR, name + ".nbt");

        try {

            CompoundTag root = new CompoundTag();
            ListTag list = new ListTag();

            RegistryOps<Tag> ops = RegistryOps.create(
                NbtOps.INSTANCE,
                mc.player.registryAccess()
            );

            for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {

                ItemStack stack = mc.player.getInventory().getItem(i);

                CompoundTag slot = new CompoundTag();

                slot.putInt("Slot", i);

                ItemStack.CODEC.encodeStart(
                    ops,
                    stack
                ).result().ifPresent(nbt ->
                    slot.put("Item", nbt)
                );

                list.add(slot);
            }

            root.put("Inventory", list);

            NbtIo.write(root, file.toPath());

            mc.player.sendSystemMessage(
                Component.literal("§aSaved inventory as '" + name + "'")
            );

        } catch (IOException e) {

            mc.player.sendSystemMessage(
                Component.literal("§cFailed to save inventory.")
            );
        }
    }


    private void load(String name) {

        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null) return;


        File file = new File(DIR, name + ".nbt");


        if (!file.exists()) {

            mc.player.sendSystemMessage(
                Component.literal("§cInventory '" + name + "' does not exist.")
            );

            return;
        }


        try {

            CompoundTag root = NbtIo.read(file.toPath());

            if (root == null) return;


            ListTag list = root.getList("Inventory")
                .orElse(new ListTag());


            RegistryOps<Tag> ops = RegistryOps.create(
                NbtOps.INSTANCE,
                mc.player.registryAccess()
            );


            mc.player.getInventory().clearContent();


            for (int i = 0; i < list.size(); i++) {

                CompoundTag slot = list.getCompound(i)
                    .orElse(new CompoundTag());


                int index = slot.getIntOr("Slot", -1);


                if (index < 0 || !slot.contains("Item"))
                    continue;


                Tag itemNbt = slot.get("Item");


                if (itemNbt == null)
                    continue;


                ItemStack stack = ItemStack.CODEC.parse(
                    ops,
                    itemNbt
                ).result().orElse(ItemStack.EMPTY);


                if (stack.isEmpty())
                    continue;


                mc.player.getInventory().setItem(index, stack);


                if (mc.player.getAbilities().instabuild) {

                    mc.getConnection().send(
                        new ServerboundSetCreativeModeSlotPacket(
                            index,
                            stack
                        )
                    );
                }
            }


            mc.player.getInventory().setChanged();
            mc.player.inventoryMenu.sendAllDataToRemote();
            mc.player.containerMenu.sendAllDataToRemote();


            mc.player.sendSystemMessage(
                Component.literal("§aLoaded inventory '" + name + "'")
            );


        } catch (IOException e) {

            mc.player.sendSystemMessage(
                Component.literal("§cFailed to load inventory.")
            );

            e.printStackTrace();
        }
    }


    private void delete(String name) {

        Minecraft mc = Minecraft.getInstance();

        if (mc.player == null) return;


        File file = new File(DIR, name + ".nbt");


        if (file.delete()) {

            mc.player.sendSystemMessage(
                Component.literal("§aDeleted inventory '" + name + "'")
            );

        } else {

            mc.player.sendSystemMessage(
                Component.literal("§cFailed to delete inventory.")
            );
        }
    }
}