package gale.engine;

import gale.Gale;
import gale.engine.clickgui.MainClickGuiWindow;
import gale.engine.hook.EngineHooks;
import gale.engine.modules.Categorys;
import gale.engine.modules.Module;
import gale.module.Category;

/**
 * Gale's port of Augustus b4.23.3's KillAura and SmartBlock
 * (gale.engine), with the Augustus code they run on (rotations, movement simulation, settings, click
 * patterns...). They show in Gale as AugScaffold, AugKillAura... next to Gale's own and B4's modules.
 *
 * <p>Augustus hooks vanilla code in places Forge has no event for (the click handling, the crosshair pick, sneaking at
 * edges, when rotations apply, the camera). Those hooks are mixins in gale.engine.mixin, the only mixins in Gale; each
 * does nothing unless an Aug module is on ({@link #isActive()}).</p>
 */
public final class EngineSetup {
   private static volatile boolean active;

   private EngineSetup() {
   }

   public static void install() {
      Engine engine = Engine.getInstance();
      // Augustus's settings measure their text with its fonts as they are built (Augustus loaded them at startup)
      gale.engine.font.FontManager.initFonts();
      engine.createCore();
      engine.createModules();
      // the engine's Telly (Augustus's Scaffold) starts from Augustus's Telly preset; a saved config still wins
      engine.getModuleManager().scaffold.loadPresetDefaults("Telly");
      // Gale's own Telly (Rise's) gives way to it
      gale.module.Module riseTelly = Gale.modules().get("Telly");
      if (riseTelly != null) {
         Gale.modules().unregister(riseTelly);
      }
      ClientManagers.init();
      for (Module m : engine.getModuleManager().getPortedModules()) {
         Gale.modules().register(m.getGaleModule());
      }
      // AutoBlock's debug as a read-only display of its own (it never touches AutoBlock)
      Gale.modules().register(new gale.module.impl.render.BlockDebug());

      // the Scaffold module's Sprint mode runs OpenB4's Scaffold (B4Port keeps it out of the module list)
      ScaffoldSprint.useForSprint(gale.b4port.module.ModuleManager.get("Scaffold"));
      for (Module m : engine.getModuleManager().getPortedModules()) {
         SettingBridge.link(m);
         if (m == engine.getModuleManager().scaffold) ScaffoldSprint.install(m.getGaleModule(), engine.getModuleManager().scaffold);
         try {
            m.onClientInit();
         } catch (Throwable t) {
            Gale.LOG.error("[Engine] {} failed onClientInit", m.getName2(), t);
         }
      }

      // on in Augustus's default setup (the saved Gale config can still switch them off)
      engine.getModuleManager().fixes.getGaleModule().setEnabled(true);
      // only settings for the others: kept out of the module list (the saved config can still show it)
      engine.getModuleManager().fixes.getGaleModule().setHidden(true);
      net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new EngineHooks.RenderEvents());
      gale.engine.ui.account.AccountHooks.install();
      gale.engine.utils.audio.WelcomeSound.install();
      EngineHooks.markInstalled();
      Gale.LOG.info("[Engine] {} engine modules installed", engine.getModuleManager().getPortedModules().size());
   }

   /** The Gale name of a ported module. */
   public static String galeName(String engineName) {
      return engineName;
   }

   public static Category galeCategory(Categorys categorys) {
      switch (categorys) {
         case MOVEMENT:
            return Category.MOVEMENT;
         case RENDER:
            return Category.RENDER;
         case PLAYER:
            return Category.PLAYER;
         case WORLD:
            return Category.WORLD;
         case FUN:
            return Category.MINIGAMES;
         case MISC:
            return Category.CLIENT;
         default:
            return Category.COMBAT;
      }
   }

   /**
    * Whether Augustus's control pipeline runs (its clicks, camera, movement packet and input): while a module that acts
    * is on (KillAura, SmartBlock) or someone holds a rotation. RotationHandler and Fixes only hold settings
    * for the others (Fixes is on by default), and TargetHud / FlagDetector only show things: alone they leave Gale on
    * vanilla's logic.
    */
   public static boolean isActive() {
      return active;
   }

   /** Whether Augustus's events reach its modules (packets, ticks, rendering): while any ported module is on. */
   public static boolean isListening() {
      return listening;
   }

   private static volatile boolean listening;
   private static int rotationHolds;

   public static void onModuleSwitched(Module module, boolean on) {
      refresh();
   }

   /** A rotation request from outside the ported modules starts (+1) or ends (-1): Augustus's pipeline runs meanwhile. */
   public static void holdRotation(int delta) {
      rotationHolds = Math.max(0, rotationHolds + delta);
      refresh();
   }

   private static boolean scriptListen, scriptAct;

   /** Gale scripts on Augustus's events: its events run while they listen, its pipeline while they hook control events. */
   public static void holdForScripts(boolean listen, boolean act) {
      scriptListen = listen;
      scriptAct = act;
      refresh();
   }

   private static void refresh() {
      boolean acting = rotationHolds > 0 || scriptAct;
      boolean any = acting || scriptListen;
      gale.engine.modules.ModuleManager manager = Engine.getInstance().getModuleManager();
      if (manager != null) {
         for (Module m : manager.getPortedModules()) {
            if (!m.isToggled() || m.alwaysEnabled || m == manager.fixes) {
               continue;
            }

            any = true;
            if (m != manager.targetHud && m != manager.flagDetector) {
               acting = true;
            }
         }
      }

      listening = any;
      if (acting != active) {
         active = acting;
         EngineHooks.onActiveChanged(acting);
      }
   }

   /** Once per tick, before anything else in the tick: deferred Augustus setting listeners, then Augustus to Gale values. */
   public static void tickHead() {
      MainClickGuiWindow.runPendingSettingListeners();
      SettingBridge.pull();
      ScaffoldSprint.sync();
      gale.engine.modules.combat.KillAura aura = Engine.getInstance().getModuleManager().killAura;
      gale.b4port.module.combat.KillAuraModule.shareTarget(aura.isToggled() ? aura.target : null);
   }
}
