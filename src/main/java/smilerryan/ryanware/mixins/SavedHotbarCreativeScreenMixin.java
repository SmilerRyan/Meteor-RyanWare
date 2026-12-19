package smilerryan.ryanware.mixins;

import net.minecraft.client.HotbarManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smilerryan.ryanware.modules_standard.Settings;

import java.util.List;

/**
 * Lets the saved hotbars tab in the creative inventory work like a chest.
 * Left or right click an empty slot to put the held item in.
 * Right click a filled slot to take the item out (or swap it with the held item).
 */
@Mixin(net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class)
public abstract class SavedHotbarCreativeScreenMixin {
    @Shadow private static CreativeModeTab selectedTab;
    @Shadow private float scrollOffs;

    @Unique private static final int LEFT_CLICK = 0;
    @Unique private static final int RIGHT_CLICK = 1;
    @Unique private static final int MIDDLE_CLICK = 2;

    @Shadow protected abstract void selectTab(CreativeModeTab creativeModeTab);

    @Inject(at = @At("HEAD"), method = "slotClicked", cancellable = true)
    private void slotClicked(@Nullable Slot slot, int slotId, int buttonNum, ContainerInput containerInput, CallbackInfo ci) {
        if (!Settings.useSavedHotbarsLikeAChest()) return;
        if (selectedTab.getType() != CreativeModeTab.Type.HOTBAR) return;

        Player player = Minecraft.getInstance().player;
        assert player != null;

        if (slot == null) {
            if (buttonNum == MIDDLE_CLICK) {
                player.inventoryMenu.setCarried(ItemStack.EMPTY);
            }
            return;
        }

        ItemStack carriedItem = player.inventoryMenu.getCarried();

        if (slotId >= 45) return;

        if (carriedItem.getItem() == Items.AIR) {
            // Right-click with an empty hand: take the item out of the saved hotbar.
            if (buttonNum == RIGHT_CLICK) {
                this.swapCarriedItemWithSavedHotbarSlot(slot, player, ci);
            }
            return;
        }

        if (buttonNum == MIDDLE_CLICK) {
            // Clear the held item, so middle click takes a full stack of the slot item.
            player.inventoryMenu.setCarried(ItemStack.EMPTY);
            return;
        }

        if (slot.getItem().isEmpty()) {
            // Put the held item into the saved hotbar slot.
            this.swapCarriedItemWithSavedHotbarSlot(slot, player, ci);
        } else {
            if (buttonNum == RIGHT_CLICK) {
                // Swap the held item with the slot item.
                this.swapCarriedItemWithSavedHotbarSlot(slot, player, ci);
            } else if (buttonNum == LEFT_CLICK) {
                // Clear the hand and default to picking a copy of the slot item.
                player.inventoryMenu.setCarried(ItemStack.EMPTY);
            }
        }
    }

    @Unique
    private void swapCarriedItemWithSavedHotbarSlot(Slot slot, Player player, CallbackInfo ci) {
        RegistryAccess registryAccess = player.level().registryAccess();
        HotbarManager hotbarManager = Minecraft.getInstance().getHotbarManager();
        int[] hotbarInfo = getHotbarWithIndex(slot);
        ItemStack slotItem = slot.getItem();
        ItemStack carriedItem = player.inventoryMenu.getCarried().copy();

        slot.set(carriedItem);
        var hotbar = hotbarManager.get(hotbarInfo[1]);
        hotbar.storeFrom(fakeInventoryWithModifiedHotbar(hotbar.load(registryAccess), hotbarInfo[0], carriedItem), registryAccess);
        hotbarManager.save();

        player.inventoryMenu.setCarried(slotItem);
        ci.cancel();
    }

    @Unique
    private Inventory fakeInventoryWithModifiedHotbar(List<ItemStack> existingItems, int slot, ItemStack itemStack) {
        assert Minecraft.getInstance().player != null;
        var player = Minecraft.getInstance().player;
        var fakeInventory = new Inventory(player, ((InventoryAccessor) player.getInventory()).getEquipment());
        var fakeInventoryAccessor = ((InventoryAccessor) fakeInventory);
        fakeInventoryAccessor.getItems().clear();
        for (int i = 0; i < existingItems.size(); i++) {
            fakeInventory.setItem(i, existingItems.get(i));
        }
        fakeInventory.setItem(slot, itemStack);

        return fakeInventory;
    }

    @Unique
    private int[] getHotbarWithIndex(Slot slot) {
        int scrollPage = Math.round(4 * scrollOffs);

        int slotRow = (slot.getContainerSlot() / 9) + scrollPage;
        int slotNumber = (((slot.x - 9) / 9) / 2);

        return new int[]{slotNumber, slotRow};
    }
}
