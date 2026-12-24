package smilerryan.ryanware.mixins;

import net.minecraft.client.HotbarManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.inventory.Hotbar;
import net.minecraft.core.RegistryAccess;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import smilerryan.ryanware.modules_standard.Settings;
import smilerryan.ryanware.utils.SavedHotbarLoadingAccess;
import smilerryan.ryanware.utils.SavedHotbarsStorage;

/**
 * Makes the saved hotbars tab in the creative inventory work like a chest.
 * The 81 saved hotbar slots are rows 0..8 of the menu items list.
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class SavedHotbarCreativeScreenMixin {
    @Shadow private static CreativeModeTab selectedTab;
    @Shadow private float scrollOffs;
    @Unique
    private CreativeModeInventoryScreen.ItemPickerMenu picker() {
        return (CreativeModeInventoryScreen.ItemPickerMenu) ((AbstractContainerScreenAccessor) this).ryanware$getMenu();
    }

    @Unique private static final int SAVED_SLOT_COUNT = 81;
    @Unique private static final int VISIBLE_ROWS = 5;
    @Unique private static final int ROW_SIZE = 9;

    @Inject(at = @At("HEAD"), method = "slotClicked", cancellable = true)
    private void slotClicked(@Nullable Slot slot, int slotId, int buttonNum, ContainerInput input, CallbackInfo ci) {
        if (!Settings.useSavedHotbarsLikeAChest()) return;
        if (selectedTab.getType() != CreativeModeTab.Type.HOTBAR) return;

        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;

        // Saved hotbar slots are the creative slots 0..44.
        if (slotId >= 0 && slotId < ROW_SIZE * VISIBLE_ROWS && slot != null) {
            if (this instanceof SavedHotbarLoadingAccess access && access.ryanware$isSavedSlotLoading(itemsIndex(slot))) {
                ci.cancel();
                return;
            }
            handleSavedSlotClick(player, slot, slotId, buttonNum, input, ci);
            return;
        }

    }

    @Unique
    private void handleSavedSlotClick(LocalPlayer player, Slot slot, int slotId, int buttonNum, ContainerInput input, CallbackInfo ci) {
        switch (input) {
            case PICKUP -> {
                pickup(player, slot, slotId, buttonNum);
                ci.cancel();
            }
            case QUICK_MOVE -> ci.cancel();
            case CLONE -> {
                if (picker().getCarried().isEmpty()) {
                    ItemStack inSlot = slot.getItem();
                    if (!inSlot.isEmpty()) {
                        picker().setCarried(inSlot.copyWithCount(inSlot.getMaxStackSize()));
                    }
                }
                ci.cancel();
            }
            case SWAP -> {
                swapWithPlayerHotbar(player, slot, slotId, buttonNum);
                ci.cancel();
            }
            case THROW -> {
                throwFromSaved(player, slot, slotId, buttonNum);
                ci.cancel();
            }
            case QUICK_CRAFT, PICKUP_ALL -> ci.cancel();
        }
    }

    @Unique
    private void pickup(LocalPlayer player, Slot slot, int slotId, int button) {
        ItemStack inSlot = slot.getItem().copy();
        ItemStack carried = picker().getCarried().copy();

        if (carried.isEmpty()) {
            if (inSlot.isEmpty()) return;

            if (button == 0) {
                // Pick up the whole stack.
                picker().setCarried(inSlot);
                setSavedSlot(slot, slotId, ItemStack.EMPTY);
            } else {
                // Pick up half (rounded up).
                int take = (inSlot.getCount() + 1) / 2;
                ItemStack taken = inSlot.copyWithCount(take);
                ItemStack left = inSlot.copyWithCount(inSlot.getCount() - take);
                picker().setCarried(taken);
                setSavedSlot(slot, slotId, left);
            }
            return;
        }

        if (inSlot.isEmpty()) {
            int put = Math.min(button == 1 ? 1 : carried.getCount(), carried.getMaxStackSize());
            ItemStack placed = carried.copyWithCount(put);
            setSavedSlot(slot, slotId, placed);
            carried.shrink(put);
            picker().setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
            return;
        }

        if (ItemStack.isSameItemSameComponents(inSlot, carried)) {
            int space = inSlot.getMaxStackSize() - inSlot.getCount();
            int put = Math.min(button == 1 ? 1 : carried.getCount(), space);
            if (put > 0) {
                ItemStack merged = inSlot.copy();
                merged.grow(put);
                setSavedSlot(slot, slotId, merged);
                carried.shrink(put);
                picker().setCarried(carried.isEmpty() ? ItemStack.EMPTY : carried);
            }
            return;
        }

        if (button == 0) {
            // Swap the held stack with the saved stack.
            setSavedSlot(slot, slotId, carried);
            picker().setCarried(inSlot);
        }
    }

    @Unique
    private void swapWithPlayerHotbar(LocalPlayer player, Slot slot, int slotId, int hotbarIndex) {
        if (hotbarIndex < 0 || hotbarIndex >= ROW_SIZE) return;
        Inventory inv = player.getInventory();
        ItemStack saved = slot.getItem().copy();
        ItemStack inHotbar = inv.getItem(hotbarIndex).copy();

        inv.setItem(hotbarIndex, saved);
        setSavedSlot(slot, slotId, inHotbar);
        player.inventoryMenu.broadcastChanges();
    }

    @Unique
    private void throwFromSaved(LocalPlayer player, Slot slot, int slotId, int button) {
        ItemStack stack = slot.getItem().copy();
        if (stack.isEmpty()) return;

        int count = button == 0 ? 1 : stack.getCount();
        ItemStack dropped = stack.copyWithCount(count);
        ItemStack left = stack.copyWithCount(stack.getCount() - count);

        setSavedSlot(slot, slotId, left.isEmpty() ? ItemStack.EMPTY : left);
        player.drop(dropped, true, Prediction.PREDICTED);
        Minecraft.getInstance().gameMode.handleCreativeModeItemDrop(dropped);
    }

    @Unique
    private int itemsIndex(Slot slot) {
        int scrollPage = Math.round(4 * this.scrollOffs);
        int containerSlot = slot.getContainerSlot();
        int row = (containerSlot / ROW_SIZE) + scrollPage;
        int col = containerSlot % ROW_SIZE;
        return row * ROW_SIZE + col;
    }

    @Unique
    private void setSavedSlot(Slot slot, int slotId, ItemStack stack) {
        ItemStack copy = stack.copy();
        int index = itemsIndex(slot);
        if (index >= 0 && index < SAVED_SLOT_COUNT) {
            picker().items.set(index, copy);
        }
        slot.set(copy.copy());
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        if (Settings.saveSavedHotbarItemsSeparately()) {
            if (index >= 0 && index < SAVED_SLOT_COUNT) {
                SavedHotbarsStorage.saveItemAsync(index, copy, player.level().registryAccess());
            }
        } else {
            saveHotbars(player);
        }
    }

    @Unique
    private void saveHotbars(Player player) {
        RegistryAccess registryAccess = player.level().registryAccess();
        HotbarManager hotbarManager = Minecraft.getInstance().getHotbarManager();
        for (int row = 0; row < ROW_SIZE; row++) {
            Inventory fakeInventory = new Inventory(player, ((InventoryAccessor) player.getInventory()).getEquipment());
            InventoryAccessor accessor = (InventoryAccessor) fakeInventory;
            accessor.getItems().clear();
            for (int col = 0; col < ROW_SIZE; col++) {
                int index = row * ROW_SIZE + col;
                ItemStack stack = index < picker().items.size() ? picker().items.get(index) : ItemStack.EMPTY;
                fakeInventory.setItem(col, stack.copy());
            }
            Hotbar hotbar = hotbarManager.get(row);
            hotbar.storeFrom(fakeInventory, registryAccess);
        }
        hotbarManager.save();
    }
}
