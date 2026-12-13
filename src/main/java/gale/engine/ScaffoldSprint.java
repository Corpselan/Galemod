package gale.engine;

import gale.engine.modules.world.Scaffold;
import gale.module.ModuleManager;
import gale.module.setting.ModeSetting;
import gale.module.setting.Setting;

import java.util.HashSet;
import java.util.Set;

/**
 * The Scaffold module (Augustus's Scaffold) with its "Sprint" mode: while Preset is Sprint, OpenB4's Scaffold (Gale's
 * port of it) runs in its place. Its settings, and B4's AutoSwap settings it uses, are shown in the Scaffold module
 * (and saved with it) only while Sprint is chosen, and Augustus's are hidden then; Preset stays in sight to switch back.
 */
public final class ScaffoldSprint {
   private static EngineGaleModule scaffold;
   private static Scaffold engine;
   private static gale.module.Module sprintModule;

   /** The module Sprint runs (taken out of the module list by EngineSetup). Before the engine's settings are linked. */
   static void useForSprint(gale.module.Module module) {
      sprintModule = module;
   }

   private ScaffoldSprint() {
   }

   /** The module the Sprint mode runs (Gale's Rise Telly). */
   public static gale.module.Module sprintModule() {
      return sprintModule;
   }

   /** The keys of the Sprint mode's settings (kept clear of in naming Augustus's). */
   static Set<String> sprintSettingKeys() {
      Set<String> out = new HashSet<>();
      for (Setting<?> s : sprintSettings()) out.add(ModuleManager.key(s.getName()));
      return out;
   }

   static void install(EngineGaleModule module, Scaffold engineScaffold) {
      scaffold = module;
      engine = engineScaffold;
      Setting<?> preset = module.getSetting("Preset");
      for (Setting<?> s : module.getSettings()) if (s != preset) s.andVisibleWhen(() -> !sprint());
      for (Setting<?> s : sprintSettings()) {
         s.andVisibleWhen(ScaffoldSprint::sprint);
         module.addSetting(s);
      }
      // Sprint is shown in every build (Dev, Beta and user)
   }

   /** The Sprint scaffold's settings, then B4's AutoSwap settings it uses. */
   private static java.util.List<Setting<?>> sprintSettings() {
      java.util.List<Setting<?>> out = new java.util.ArrayList<>();
      if (sprintModule() != null) out.addAll(sprintModule().getSettings());
      out.addAll(gale.b4port.module.player.AutoSwapModule.galeSettings());
      return out;
   }

   /** Sprint runs and B4's Scaffold has blocks to place: Augustus's KillAura gives way, as B4's KillAura does. */
   public static boolean scaffolding() {
      return sprintModule() != null && sprintModule().isEnabled() && sprint() && scaffold != null && scaffold.isEnabled()
         && gale.b4port.module.player.AutoSwapModule.countBlocks() > 0;
   }

   static boolean handles(EngineGaleModule module) {
      return module != null && module == scaffold;
   }

   private static boolean sprint() {
      return engine != null && engine.isSprintMode();
   }

   /** Augustus's Scaffold or the Sprint one runs, as the module is on and the mode is chosen (on switching and every tick). */
   static void sync() {
      if (scaffold == null) return;
      boolean on = scaffold.isEnabled(), sprint = sprint(), want = on && sprint;
      engine.galeSwitched(on && !sprint);
      if (sprintModule() == null) return;
      // only on a change of what Scaffold wants
      if (lastWant == null || want != lastWant) {
         lastWant = want;
         if (sprintModule().isEnabled() != want) sprintModule().setEnabled(want);
      } else if (want && !sprintModule().isEnabled()) {
         // the Sprint scaffold switched itself off (Disable On Flag...): so does the module
         lastWant = false;
         scaffold.setEnabled(false);
      }
   }

   private static Boolean lastWant;
}
