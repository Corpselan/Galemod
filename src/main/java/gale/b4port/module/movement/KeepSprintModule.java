package gale.b4port.module.movement;

import gale.b4port.module.Category;
import gale.b4port.module.Module;
import gale.b4port.module.ModuleManager;
import gale.b4port.module.setting.ButtonSetting;
import gale.b4port.module.setting.SliderSetting;
import gale.event.impl.AttackEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Vec3;

/**
 * OpenB4's KeepSprint: a hit that knocks back slows you by "Slow" percent instead of vanilla's 40%, and keeps your
 * sprint unless "Disable sprinting". Vanilla instead while jumping ("Disable while jumping") or, with "Only reduce reach
 * hits", for hits from within 3 blocks. Gale does your side of the hit with these values (AttackEvent), for every
 * attack: a click, KillAura's, a script's.
 */
public class KeepSprintModule extends Module {
    public static KeepSprintModule instance;
    public static SliderSetting slow;
    public static ButtonSetting disableWhileJumping, disableSprinting, onlyReduceReachHits;

    public KeepSprintModule(int key) {
        super("KeepSprint", Category.movement, key);
        instance = this;
        on(AttackEvent.class, e -> {
            if (isRunning() && !e.isCancelled()) attackSlowdown(e);
        });
    }

    @Override
    public void link() {
        slow = (SliderSetting) ModuleManager.setting(this, "Slow");
        disableWhileJumping = (ButtonSetting) ModuleManager.setting(this, "Disable while jumping");
        disableSprinting = (ButtonSetting) ModuleManager.setting(this, "Disable sprinting");
        onlyReduceReachHits = (ButtonSetting) ModuleManager.setting(this, "Only reduce reach hits");
    }

    /** B4's onAttackSlowdown. */
    private static void attackSlowdown(AttackEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        boolean vanilla = false;
        if (disableWhileJumping.isToggled() && !mc.thePlayer.onGround) {
            vanilla = true;
        } else if (onlyReduceReachHits.isToggled() && !mc.thePlayer.capabilities.isCreativeMode) {
            double d = -1.0;
            Vec3 eyes = mc.thePlayer.getPositionEyes(1.0f);
            // B4 measures to its KillAura's target or, with Reach on, to what you aim at; in Gale: KillAura's target
            gale.engine.modules.combat.KillAura aura = gale.engine.Engine.getInstance().getModuleManager().killAura;
            gale.module.Module reach = gale.Gale.modules().get("Reach");
            if (aura != null && aura.isToggled() && aura.target != null) {
                d = eyes.distanceTo(aura.target.getPositionEyes(1.0f));
            } else if (reach != null && reach.isEnabled() && mc.objectMouseOver != null && mc.objectMouseOver.hitVec != null) {
                d = eyes.distanceTo(mc.objectMouseOver.hitVec);
            }
            if (d != -1.0 && d <= 3.0) {
                vanilla = true;
            }
        }
        if (vanilla) {
            e.slowdown = AttackEvent.VANILLA_SLOWDOWN;
            e.keepSprint = false;
        } else {
            e.slowdown = (100.0 - slow.getInput()) / 100.0;
            e.keepSprint = !disableSprinting.isToggled();
        }
    }
}
