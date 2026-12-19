package smilerryan.ryanware.modules_standard.automation;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import smilerryan.ryanware.RyanWare;

public class AutoWalkForwards extends Module {

    public enum Mode {
        Walk,
        WalkSprint,
        WalkSneak
    }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("How to walk: walk, walk and sprint, or walk and sneak.")
        .defaultValue(Mode.Walk)
        .build()
    );

    private final Setting<Boolean> autoJump = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-jump")
        .description("Automatically holds the jump key.")
        .defaultValue(false)
        .build()
    );

    public AutoWalkForwards() {
        super(RyanWare.CATEGORY_STANDARD, RyanWare.modulePrefix_standard + "Auto-Walk-Forwards", "Automatically presses forwardKey for you.");
    }

    @Override
    public void onDeactivate() {
        if (mc.options == null) return;
        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyShift.setDown(false);
        mc.options.keyJump.setDown(false);
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.options == null) return;

        mc.options.keyUp.setDown(true);
        mc.options.keySprint.setDown(mode.get() == Mode.WalkSprint);
        mc.options.keyShift.setDown(mode.get() == Mode.WalkSneak);

        if (autoJump.get()) {
            mc.options.keyJump.setDown(!mc.options.keyShift.isDown());
        }
    }

}
