package smilerryan.ryanware.modules;

import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.InteractionHand;
import smilerryan.ryanware.RyanWare;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class AutoClickPlayers extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public enum AttackMode {
        Everyone, Friends, Specific, EveryoneExceptSpecific
    }

    public enum ContainerInput {
        LeftClick, RightClick
    }

    public enum DelayMode {
        Fixed, Random
    }

    private final Setting<AttackMode> attackMode = sgGeneral.add(new EnumSetting.Builder<AttackMode>()
        .name("attack-mode")
        .defaultValue(AttackMode.Everyone)
        .build()
    );

    private final Setting<List<String>> playerList = sgGeneral.add(new StringListSetting.Builder()
        .name("player-list")
        .defaultValue()
        .build()
    );

    private final Setting<ContainerInput> clickType = sgGeneral.add(new EnumSetting.Builder<ContainerInput>()
        .name("click-type")
        .defaultValue(ContainerInput.LeftClick)
        .build()
    );

    private final Setting<DelayMode> delayMode = sgGeneral.add(new EnumSetting.Builder<DelayMode>()
        .name("delay-mode")
        .defaultValue(DelayMode.Fixed)
        .build()
    );

    private final Setting<Integer> fixedTicks = sgGeneral.add(new IntSetting.Builder()
        .name("fixed-ticks")
        .defaultValue(10)
        .min(1)
        .visible(() -> delayMode.get() == DelayMode.Fixed)
        .build()
    );

    private final Setting<Integer> minTicks = sgGeneral.add(new IntSetting.Builder()
        .name("min-ticks")
        .defaultValue(6)
        .min(1)
        .visible(() -> delayMode.get() == DelayMode.Random)
        .build()
    );

    private final Setting<Integer> maxTicks = sgGeneral.add(new IntSetting.Builder()
        .name("max-ticks")
        .defaultValue(12)
        .min(1)
        .visible(() -> delayMode.get() == DelayMode.Random)
        .build()
    );

    private int tickTimer = 0;
    private int nextDelay = 0;

    public AutoClickPlayers() {
        super(            RyanWare.CATEGORY_MOVEMENT_COMBAT,
            RyanWare.modulePrefix_extras + "Auto-Click-Players",
            "Automatically clicks on players you are looking at.");
    }

    @Override
    public void onActivate() {
        resetDelay();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null) return;

        Entity target = mc.crosshairPickEntity;
        if (!(target instanceof Player player)) return;
        if (player == mc.player) return;
        if (!passesFilter(player)) return;

        tickTimer++;
        if (tickTimer < nextDelay) return;

        if (clickType.get() == ContainerInput.LeftClick) {
            mc.gameMode.attack(mc.player, player);
            mc.player.swing(InteractionHand.MAIN_HAND, mc.player.getItemInHand(InteractionHand.MAIN_HAND).getInteractAnimation(), false);
        } else {
            mc.gameMode.interact(mc.player, player, new EntityHitResult(player), InteractionHand.MAIN_HAND);
        }

        resetDelay();
    }

    private void resetDelay() {
        tickTimer = 0;
        nextDelay = delayMode.get() == DelayMode.Fixed
            ? fixedTicks.get()
            : ThreadLocalRandom.current().nextInt(minTicks.get(), maxTicks.get() + 1);
    }

    private boolean passesFilter(Player player) {
        String name = player.getGameProfile().name();

        return switch (attackMode.get()) {
            case Everyone -> true;
            case Friends -> Friends.get().isFriend(player);
            case Specific -> playerList.get().stream().anyMatch(s -> name.equalsIgnoreCase(s));
            case EveryoneExceptSpecific -> playerList.get().stream().noneMatch(s -> name.equalsIgnoreCase(s));
        };
    }
}
