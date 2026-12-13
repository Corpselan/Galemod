package gale.devtest;

import gale.Gale;
import gale.module.Category;
import gale.module.Module;
import gale.module.impl.client.LegitMode;
import gale.ui.ClickGui;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;

import java.util.List;

/** LegitMode: what it switches off and hides, and that nothing switches it back on (runs after the spray tests). */
final class LegitTest {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final String[] BLOCKED = { "KillAura", "Velocity", "KeepSprint", "Scaffold", "AutoDef" };
    private static final String CLICKER = "AutoClicker";

    private LegitTest() { }

    private static Module module(String name) { return Gale.modules().get(name); }

    private static void check(String what, boolean ok, Object detail) { DevTest.check(what, ok, String.valueOf(detail)); }

    static void phases() {
        DevTest.PHASES.add(new DevTest.Phase("Legit mode on", 60, () -> {
            for (String n : BLOCKED) module(n).setEnabled(true);
            module("Sprint").setEnabled(true);
            module("PlayerESP").setEnabled(true);
            module(CLICKER).setEnabled(true);
            module("KillAura").setKey(Keyboard.KEY_K);
            check("they were on", module("KillAura").isEnabled() && module("Scaffold").isEnabled(), "");
            Gale.modules().get(LegitMode.class).setEnabled(true);
            for (String n : BLOCKED) check(n + " is switched off", !module(n).isEnabled(), "");
            check("Sprint and the render modules stay", module("Sprint").isEnabled() && module(CLICKER).isEnabled() && module("PlayerESP").isEnabled(), "");
            List<Module> movement = Gale.modules().visibleIn(Category.MOVEMENT);
            check("only Sprint left in Movement", movement.size() == 1 && movement.get(0) == module("Sprint"), movement);
            List<Module> combat = Gale.modules().visibleIn(Category.COMBAT);
            check("only AutoClicker left in Combat", combat.size() == 1 && combat.get(0) == module(CLICKER), combat);
            check("Player and World are gone", Gale.modules().visibleIn(Category.PLAYER).isEmpty()
                && Gale.modules().visibleIn(Category.WORLD).isEmpty(), "");
            Gale.modules().onKey(Keyboard.KEY_K, true);
            Gale.modules().onKey(Keyboard.KEY_K, false);
            check("the key does nothing", !module("KillAura").isEnabled(), "");
            module("KillAura").toggle();
            gale.engine.Engine.getInstance().getModuleManager().killAura.setToggled(true);
            check("nor do commands, scripts and the engine", !module("KillAura").isEnabled() && !gale.engine.Engine.getInstance().getModuleManager().killAura.isToggled(), "");
            ClickGui gui = new ClickGui();
            gui.select(Category.PLAYER);
            mc.displayGuiScreen(gui);
        }, t -> {
            if (t == 20 && mc.currentScreen instanceof ClickGui) ((ClickGui) mc.currentScreen).select(Category.COMBAT);
            if (t == 20) ClickGui.setExpanded(module(CLICKER), true);
            if (t == 33) ClickGui.setExpanded(module(CLICKER), false);
            if (t == 30) DevTest.shot = "legit-01-combat";
            if (t == 35 && mc.currentScreen instanceof ClickGui) ((ClickGui) mc.currentScreen).select(Category.CLIENT);
            if (t == 45) DevTest.shot = "legit-02-client";
        }, () -> mc.displayGuiScreen(null)));

        DevTest.PHASES.add(new DevTest.Phase("Legit mode in configs", 30, () -> {
            // a profile where it is off and KillAura on, loaded while it is on, and the other way round
            Module legit = Gale.modules().get(LegitMode.class);
            check("saved with it on", Gale.config().save("legit-on"), Gale.config().lastError());
            legit.setEnabled(false);
            check("off: nothing comes back by itself", !module("KillAura").isEnabled() && !module("Scaffold").isEnabled(), "");
            check("off: all visible again", !Gale.modules().visibleIn(Category.COMBAT).isEmpty() && !Gale.modules().visibleIn(Category.PLAYER).isEmpty(), "");
            Gale.modules().onKey(Keyboard.KEY_K, true);
            check("off: the key works again", module("KillAura").isEnabled(), module("KillAura").getKey());
            check("saved with it off", Gale.config().save("legit-off"), Gale.config().lastError());
            Gale.config().load("legit-on");
            check("a config with it on", legit.isEnabled() && !module("KillAura").isEnabled(), "");
            Gale.config().load("legit-off");
            check("a config with it off", !legit.isEnabled() && module("KillAura").isEnabled(), "");
            module("KillAura").setEnabled(false);
        }, t -> { }, () -> { }));
    }
}
