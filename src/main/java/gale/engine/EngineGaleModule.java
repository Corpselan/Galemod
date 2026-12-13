package gale.engine;

import gale.engine.modules.Module;
import gale.module.Category;
import gale.module.setting.Setting;

/**
 * The Gale module standing for one ported Augustus module ("Aug" + its name): Gale lists it, binds it, saves it and
 * switches it; switching runs the Augustus module's own toggle order ({@link Module#galeSwitched}). The Augustus
 * module's settings appear here through {@link SettingBridge}.
 */
public final class EngineGaleModule extends gale.module.Module {
   private final Module engineModule;

   public EngineGaleModule(Module engineModule, String name, Category category) {
      super(name, category, "");
      this.engineModule = engineModule;
      if (engineModule.alwaysEnabled) {
         // Augustus's always-on modules (RotationHandler) hold settings the others read: always on in Gale too
         this.alwaysOn();
      }
   }

   public Module getEngineModule() {
      return this.engineModule;
   }

   @Override
   protected void onEnable() {
      if (ScaffoldSprint.handles(this)) ScaffoldSprint.sync();
      else this.engineModule.galeSwitched(true);
   }

   @Override
   protected void onDisable() {
      if (ScaffoldSprint.handles(this)) ScaffoldSprint.sync();
      else this.engineModule.galeSwitched(false);
   }

   @Override
   public String getSuffix() {
      String suffix = this.engineModule.getRawSuffix();
      return suffix == null || suffix.isEmpty() ? null : suffix;
   }

   @Override
   public String getInfo() {
      if (!this.engineModule.isToggled()) {
         return null;
      }

      try {
         String status = this.engineModule.getDebugStatus();
         return status == null || status.isEmpty() ? null : status;
      } catch (Throwable t) {
         return null;
      }
   }

   /** Adds a setting made by the bridge (Gale's add is protected). */
   public <S extends Setting<?>> S addSetting(S setting) {
      return this.add(setting);
   }
}
