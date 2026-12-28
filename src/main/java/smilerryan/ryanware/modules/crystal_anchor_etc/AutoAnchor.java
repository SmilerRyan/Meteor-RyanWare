package smilerryan.ryanware.modules.crystal_anchor_etc;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.item.Items;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import smilerryan.ryanware.RyanWare;

public class AutoAnchor extends Module {

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> fill = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-fill")
        .description("Automatically interacts with anchors using Glowstone.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> explode = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-explode")
        .description("Automatically triggers explosion on charged anchors.")
        .defaultValue(true)
        .build()
    );
    
    public AutoAnchor() {
        super(RyanWare.CATEGORY_MOVEMENT_COMBAT, RyanWare.modulePrefix_extras + "Auto-Anchor", "Automatically fills or explodes respawn anchors.");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (!(mc.hitResult instanceof BlockHitResult hit)) return;
        if (!mc.level.getBlockState(hit.getBlockPos()).is(Blocks.RESPAWN_ANCHOR)) return;
        int currentCharges = mc.level.getBlockState(hit.getBlockPos()).getValue(RespawnAnchorBlock.CHARGE);
        if (fill.get() && currentCharges == 0) {
            FindItemResult glowstone = InvUtils.findInHotbar(Items.GLOWSTONE);
            if (glowstone.found()) {
                InvUtils.swap(glowstone.slot(), false);
                mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
            }
        }
        if (explode.get() && currentCharges > 0) {
            if (mc.player.getMainHandItem().is(Items.GLOWSTONE)) {
                for (int i = 0; i < 9; i++) {
                    if (!mc.player.getInventory().getItem(i).is(Items.GLOWSTONE)) {
                        InvUtils.swap(i, false);
                        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                        break;
                    }
                }
            }
        }
    }
}