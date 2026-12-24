package smilerryan.ryanware.mixins;

import net.minecraft.client.HotbarManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.inventory.Hotbar;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smilerryan.ryanware.modules_standard.Settings;
import smilerryan.ryanware.utils.SavedHotbarLoadingAccess;
import smilerryan.ryanware.utils.SavedHotbarsStorage;

import java.lang.ref.WeakReference;
import java.util.Set;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class SavedHotbarSelectTabMixin extends AbstractContainerScreen<CreativeModeInventoryScreen.ItemPickerMenu> implements SavedHotbarLoadingAccess {
    @Shadow private static CreativeModeTab selectedTab;
    @Shadow private static SimpleContainer CONTAINER;
    @Shadow private float scrollOffs;
    @Unique private static WeakReference<SavedHotbarSelectTabMixin> ryanware$activeScreen = new WeakReference<>(null);
    @Unique private final boolean[] ryanware$loadingSlots = new boolean[SavedHotbarsStorage.SLOT_COUNT];

    public SavedHotbarSelectTabMixin(CreativeModeInventoryScreen.ItemPickerMenu abstractContainerMenu, Inventory inventory, Component component) {
        super(abstractContainerMenu, inventory, component);
    }

    @Shadow
    protected abstract void selectTab(CreativeModeTab creativeModeTab);

    @Inject(at = @At("TAIL"), method = "selectTab", cancellable = true)
    private void selectTab(CreativeModeTab creativeModeTab, CallbackInfo ci) {
        if (selectedTab.getType() != CreativeModeTab.Type.HOTBAR) return;

        boolean likeChest = Settings.useSavedHotbarsLikeAChest();
        boolean separate = Settings.saveSavedHotbarItemsSeparately();
        if (!likeChest && !separate) return;

        if (separate) {
            ryanware$activeScreen = new WeakReference<>(this);
            SavedHotbarsStorage.setChangeListener(SavedHotbarSelectTabMixin::ryanware$reloadActiveScreen);
            ryanware$loadSavedHotbars();
        } else {
            HotbarManager hotbarManager = Minecraft.getInstance().getHotbarManager();
            RegistryAccess registryAccess = Minecraft.getInstance().player.level().registryAccess();
            (this.menu).items.clear();
            for (int i = 0; i < 9; ++i) {
                Hotbar hotbar = hotbarManager.get(i);
                if (hotbar.isEmpty()) {
                    for (int j = 0; j < 9; ++j) {
                        (this.menu).items.add(ItemStack.EMPTY);
                    }
                    continue;
                }
                this.menu.items.addAll(hotbar.load(registryAccess));
            }
            this.menu.scrollTo(this.scrollOffs);
        }
        ci.cancel();
    }

    @Override
    public boolean ryanware$isSavedSlotLoading(int index) {
        return index >= 0 && index < ryanware$loadingSlots.length && ryanware$loadingSlots[index];
    }

    @Unique
    private static void ryanware$reloadActiveScreen(Set<Integer> changedSlots, boolean reloadAll) {
        SavedHotbarSelectTabMixin screen = ryanware$activeScreen.get();
        if (screen != null) screen.ryanware$onHotbarFilesChanged(changedSlots, reloadAll);
    }

    @Unique
    private void ryanware$onHotbarFilesChanged(Set<Integer> changedSlots, boolean reloadAll) {
        if (!Settings.saveSavedHotbarItemsSeparately()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != this) return;
        if (selectedTab.getType() != CreativeModeTab.Type.HOTBAR) return;
        if (reloadAll) {
            ryanware$loadSavedHotbars();
            return;
        }
        if (mc.player == null) return;
        RegistryAccess registry = mc.player.level().registryAccess();
        for (int index : changedSlots) {
            if (SavedHotbarsStorage.isLocalWriteCurrent(index)) continue;
            SavedHotbarsStorage.loadSlotAsync(index, registry, stack -> {
                if (mc.gui.screen() != this) return;
                if (selectedTab.getType() != CreativeModeTab.Type.HOTBAR) return;
                if (!Settings.saveSavedHotbarItemsSeparately()) return;
                ryanware$setSlotItem(index, stack);
            });
        }
    }

    @Unique
    private void ryanware$loadSavedHotbars() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        RegistryAccess registry = mc.player.level().registryAccess();

        this.menu.items.clear();
        for (int i = 0; i < SavedHotbarsStorage.SLOT_COUNT; i++) {
            ryanware$loadingSlots[i] = true;
            this.menu.items.add(new ItemStack(Items.BARRIER));
        }
        this.menu.scrollTo(this.scrollOffs);

        SavedHotbarsStorage.loadEachAsync(registry, (index, stack) -> {
            if (mc.gui.screen() != this) return;
            if (selectedTab.getType() != CreativeModeTab.Type.HOTBAR) return;
            if (!Settings.saveSavedHotbarItemsSeparately()) return;
            ryanware$setSlotItem(index, stack);
        });
    }

    @Unique
    private void ryanware$setSlotItem(int index, ItemStack stack) {
        if (index < 0 || index >= this.menu.items.size()) return;
        if (index < ryanware$loadingSlots.length) {
            ryanware$loadingSlots[index] = false;
        }
        this.menu.items.set(index, stack);
        int scrollPage = Math.max(0, Math.round(4 * this.scrollOffs));
        int row = index / 9 - scrollPage;
        int col = index % 9;
        if (row >= 0 && row < 5) {
            CONTAINER.setItem(row * 9 + col, stack);
        }
    }

    @Inject(at = @At("TAIL"), method = "mouseScrolled")
    private void mouseScrolled(double d, double e, double f, double g, CallbackInfoReturnable<Boolean> cir) {
        if (Settings.saveSavedHotbarItemsSeparately()) return;
        if (!Settings.useSavedHotbarsLikeAChest()) return;
        if (selectedTab.getIconItem().getItem() == Items.BOOKSHELF) {
            float scroll = this.scrollOffs;
            this.selectTab(selectedTab);
            this.scrollOffs = scroll;
            this.menu.scrollTo(scroll);
        }
    }
}
