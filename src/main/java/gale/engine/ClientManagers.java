package gale.engine;

import gale.engine.modules.ModuleManager;
import gale.engine.settings.SettingManager;
import gale.rotation.RotationController;

/** Augustus's static shortcuts to its managers (filled in by {@link AugPort#install()} as they are built). */
public class ClientManagers {
   public static ModuleManager moduleManager;
   public static SettingManager settingManager;
   public static RotationController rotationController;

   public static void init() {
      rotationController = Engine.getInstance().getRotationController();
      settingManager = Engine.getInstance().getSettingManager();
      moduleManager = Engine.getInstance().getModuleManager();
   }
}
