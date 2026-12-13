package gale.module.impl.client;

import gale.Gale;
import gale.core.Notifications;
import gale.event.Priority;
import gale.event.impl.TickEvent;
import gale.module.Category;
import gale.module.Module;
import gale.module.ModuleManager;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Playing clean: while it is on, of Combat and Movement only AutoClicker and Sprint are left, and Player and World are
 * gone. The others are switched off at once, left out of the settings screens, and cannot be switched on by anything
 * (their keys, commands, scripts, a config). Their keys and settings stay; switched off here, they do not come back on
 * by themselves.
 */
public final class LegitMode extends Module {
    private static LegitMode instance;
    /** by ModuleManager.key */
    private static final Set<String> ALLOWED = new HashSet<>(Arrays.asList("sprint", "autoclicker", "autoclick"));

    public LegitMode() {
        super("绿玩模式", Category.CLIENT, "战斗和移动里只留 AutoClicker 和 Sprint，玩家和世界整类隐藏；其他的马上关掉，按键也打不开");
        instance = this;
        // also what comes later (a script's module that starts on)
        onAlways(TickEvent.Pre.class, Priority.HIGHEST, e -> switchOff());
    }

    /** Whether this module is hidden and kept off now. */
    public static boolean blocks(Module m) {
        if (instance == null || !instance.isEnabled()) return false;
        switch (m.getCategory()) {
            case PLAYER:
            case WORLD:
                return true;
            case COMBAT:
            case MOVEMENT:
                return !ALLOWED.contains(ModuleManager.key(m.getName()));
            default:
                return false;
        }
    }

    @Override
    protected void onEnable() {
        int n = switchOff();
        if (mc.thePlayer != null && n > 0) Notifications.info("绿玩模式：关掉了 " + n + " 个功能");
    }

    /** Returns how many were on. Modules that are always on only hold settings. */
    private static int switchOff() {
        int n = 0;
        boolean notes = Notifications.toggles;
        for (Module m : Gale.modules().all()) {
            if (!m.isEnabled() || m.isAlwaysOn() || !blocks(m)) continue;
            // one note for all of them
            Notifications.toggles = false;
            m.setEnabled(false);
            n++;
        }
        Notifications.toggles = notes;
        return n;
    }
}
