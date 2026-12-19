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
            handleSavedSlotClick(player, slot, slotId, buttonNum, input, ci);
            return;
        }

        // Shift-click a player hotbar slot: move into the saved hotbars.
        if (slot != null && slotId >= ROW_SIZE * VISIBLE_ROWS && input == ContainerInput.QUICK_MOVE) {
            if (quickMoveToSaved(player, slot)) ci.cancel();
        }
    }

    @Unique
    private void handleSavedSlotClick(LocalPlayer player, Slot slot, int slotId, int buttonNum, ContainerInput input, CallbackInfo ci) {
        switch (input) {
            case PICKUP -> {
                pickup(player, slot, slotId, buttonNum);
                ci.cancel();
            }
            case QUICK_MOVE -> {
                quickMoveFromSaved(player, slot, slotId);
                ci.cancel();
            }
            case CLONE -> {
                ItemStack inSlot = slot.getItem();
                if (!inSlot.isEmpty()) {
                    picker().setCarried(inSlot.copyWithCount(inSlot.getMaxStackSize()));
                } else if (!picker().getCarried().isEmpty()) {
                    picker().setCarried(ItemStack.EMPTY);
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
    private void quickMoveFromSaved(LocalPlayer player, Slot slot, int slotId) {
        ItemStack stack = slot.getItem().copy();
        if (stack.isEmpty()) return;
        Inventory inv = player.getInventory();

        // Merge into the main inventory first, then the hotbar.
        for (int i = ROW_SIZE; i < inv.getContainerSize() && !stack.isEmpty(); i++) {
            stack = mergeInto(inv.getItem(i), stack, inv, i);
        }
        for (int i = 0; i < ROW_SIZE && !stack.isEmpty(); i++) {
            stack = mergeInto(inv.getItem(i), stack, inv, i);
        }
        for (int i = ROW_SIZE; i < inv.getContainerSize() && !stack.isEmpty(); i++) {
            if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, stack);
                stack = ItemStack.EMPTY;
            }
        }
        for (int i = 0; i < ROW_SIZE && !stack.isEmpty(); i++) {
            if (inv.getItem(i).isEmpty()) {
                inv.setItem(i, stack);
                stack = ItemStack.EMPTY;
            }
        }

        setSavedSlot(slot, slotId, stack);
        player.inventoryMenu.broadcastChanges();
    }

    @Unique
    private boolean quickMoveToSaved(LocalPlayer player, Slot slot) {
        ItemStack stack = slot.getItem().copy();
        if (stack.isEmpty()) return false;

        // Merge into matching saved stacks first.
        for (int i = 0; i < SAVED_SLOT_COUNT && !stack.isEmpty(); i++) {
            ItemStack saved = picker().items.get(i);
            if (!saved.isEmpty() && ItemStack.isSameItemSameComponents(saved, stack)) {
                int space = saved.getMaxStackSize() - saved.getCount();
                if (space > 0) {
                    int put = Math.min(space, stack.getCount());
                    ItemStack merged = saved.copy();
                    merged.grow(put);
                    setSavedAt(player, i, merged);
                    stack.shrink(put);
                }
            }
        }

        // Then fill empty saved slots.
        for (int i = 0; i < SAVED_SLOT_COUNT && !stack.isEmpty(); i++) {
            if (picker().items.get(i).isEmpty()) {
                ItemStack placed = stack.copyWithCount(Math.min(stack.getCount(), stack.getMaxStackSize()));
                setSavedAt(player, i, placed);
                stack.shrink(placed.getCount());
            }
        }

        slot.set(stack);
        player.inventoryMenu.broadcastChanges();
        saveHotbars(player);
        return true;
    }

    @Unique
    private ItemStack mergeInto(ItemStack target, ItemStack moving, Inventory inv, int index) {
        if (target.isEmpty() || !ItemStack.isSameItemSameComponents(target, moving)) return moving;
        int space = target.getMaxStackSize() - target.getCount();
        if (space <= 0) return moving;
        int put = Math.min(space, moving.getCount());
        ItemStack merged = target.copy();
        merged.grow(put);
        inv.setItem(index, merged);
        ItemStack left = moving.copy();
        left.shrink(put);
        return left.isEmpty() ? ItemStack.EMPTY : left;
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
        if (player != null) saveHotbars(player);
    }

    @Unique
    private void setSavedAt(Player player, int index, ItemStack stack) {
        picker().items.set(index, stack.copy());
        int scrollPage = Math.round(4 * this.scrollOffs);
        int visible = index - scrollPage * ROW_SIZE;
        if (visible >= 0 && visible < ROW_SIZE * VISIBLE_ROWS) {
            picker().getSlot(visible).set(stack.copy());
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
