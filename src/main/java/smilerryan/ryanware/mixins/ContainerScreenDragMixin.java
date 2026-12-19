package smilerryan.ryanware.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import smilerryan.ryanware.modules_standard.Settings;

import java.util.HashSet;
import java.util.Set;

@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenDragMixin<T extends AbstractContainerMenu> {

    @Shadow
    protected T menu;

    @Shadow
    protected int leftPos;

    @Shadow
    protected int topPos;

    @Shadow
    protected abstract void slotClicked(Slot slot, int slotId, int button, ContainerInput input);

    @Unique
    private Set<Slot> ryanware$movedSlots = null;

    @Unique
    private Set<Slot> ryanware$movedSlots() {
        if (ryanware$movedSlots == null) ryanware$movedSlots = new HashSet<>();
        return ryanware$movedSlots;
    }

    @Unique
    private Slot ryanware$pendingSlot = null;

    @Unique
    private boolean ryanware$dragging = false;

    @Unique
    private Settings.DragClickMode ryanware$mode() {
        return Settings.dragClickMode();
    }

    @Unique
    private boolean ryanware$plainDragAllowed(boolean shiftDown) {
        if (shiftDown) return false;
        Settings.DragClickMode mode = ryanware$mode();
        return mode == Settings.DragClickMode.WHEN_NOT_HOLDING_SHIFT || mode == Settings.DragClickMode.ALWAYS;
    }

    @Unique
    private boolean ryanware$shiftDragAllowed(boolean shiftDown) {
        if (!shiftDown) return false;
        Settings.DragClickMode mode = ryanware$mode();
        return mode == Settings.DragClickMode.WHEN_HOLDING_SHIFT || mode == Settings.DragClickMode.ALWAYS;
    }

    @Unique
    private Slot ryanware$getSlotAt(double mouseX, double mouseY) {
        for (Slot slot : menu.slots) {
            if (mouseX >= leftPos + slot.x && mouseX < leftPos + slot.x + 16
                && mouseY >= topPos + slot.y && mouseY < topPos + slot.y + 16) {
                return slot;
            }
        }
        return null;
    }

    @Unique
    private void ryanware$quickMove(Slot slot, Minecraft mc) {
        if (slot == null || !slot.hasItem() || !slot.allowModification(mc.player)) return;
        if (!ryanware$movedSlots().add(slot)) return;
        slotClicked(slot, slot.index, 0, ContainerInput.QUICK_MOVE);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void ryanware$mouseClickHold(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
        // Left button in SDL/26.3 input is 1.
        if (event.button() != 1) return;
        if (!ryanware$plainDragAllowed(event.hasShiftDown())) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return;
        if (!menu.getCarried().isEmpty()) return;

        Slot slot = ryanware$getSlotAt(event.x(), event.y());
        if (slot == null || !slot.hasItem() || !slot.allowModification(mc.player)) return;

        // Do not pick the stack up yet. Wait to see if the mouse is dragged.
        ryanware$pendingSlot = slot;
        ryanware$dragging = false;
        ryanware$movedSlots().clear();
        cir.setReturnValue(true);
    }

    @Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
    private void ryanware$mouseDragMove(MouseButtonEvent event, double dragX, double dragY, CallbackInfoReturnable<Boolean> cir) {
        if (event.button() != 1) return;
        if (ryanware$mode() == Settings.DragClickMode.DISABLED) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return;
        if (!menu.getCarried().isEmpty()) return;

        if (ryanware$pendingSlot != null) {
            Slot slot = ryanware$getSlotAt(event.x(), event.y());

            if (!ryanware$dragging) {
                if (slot == null || slot == ryanware$pendingSlot) {
                    cir.setReturnValue(true);
                    return;
                }
                ryanware$dragging = true;
                ryanware$quickMove(ryanware$pendingSlot, mc);
            }

            ryanware$quickMove(slot, mc);
            cir.setReturnValue(true);
            return;
        }

        // Shift + hold left click + drag moves items.
        if (!ryanware$shiftDragAllowed(event.hasShiftDown())) return;

        Slot slot = ryanware$getSlotAt(event.x(), event.y());
        ryanware$quickMove(slot, mc);
        if (ryanware$movedSlots().contains(slot)) cir.setReturnValue(true);
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void ryanware$mouseRelease(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (ryanware$pendingSlot != null) {
            Slot pending = ryanware$pendingSlot;
            boolean dragged = ryanware$dragging;
            ryanware$pendingSlot = null;
            ryanware$dragging = false;
            ryanware$movedSlots().clear();

            if (!dragged) {
                // It was a normal single click. Pick the stack up as usual.
                Minecraft mc = Minecraft.getInstance();
                if (mc.player != null && mc.gameMode != null && menu.getCarried().isEmpty()
                    && pending.hasItem() && pending.allowModification(mc.player)) {
                    slotClicked(pending, pending.index, 0, ContainerInput.PICKUP);
                }
            }

            cir.setReturnValue(true);
            return;
        }

        ryanware$movedSlots().clear();
    }
}
