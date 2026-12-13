package gale.engine;

import gale.engine.clickgui.ClickGuiScreen;
import gale.engine.commands.CommandManager;
import gale.engine.modules.ModuleManager;
import gale.engine.settings.SettingManager;
import gale.engine.utils.PlayerRotationHandler;
import gale.engine.utils.input.MouseWheelTracker;
import gale.rotation.RotationController;
import gale.rotation.YawPitchHelper;
import net.minecraft.client.Minecraft;

/**
 * Augustus's client singleton, cut down to what the ported modules use: the rotation controller and the camera
 * angles (YawPitchHelper), the module manager, the setting manager and a few UI stand-ins. Built by
 * {@link AugPort#install()} in this order, so module constructors can already reach the managers through
 * {@link ClientManagers}.
 */
public final class Engine {
   private static final Engine INSTANCE = new Engine();
   private YawPitchHelper yawPitchHelper;
   private RotationController rotationController;
   private SettingManager settingManager;
   private ModuleManager moduleManager;
   private final ClickGuiScreen clickGui = new ClickGuiScreen();
   private final CommandManager commandManager = new CommandManager();
   private final MouseWheelTracker mouseWheelTracker = new MouseWheelTracker();
   private int clientColor = -14052642;

   private Engine() {
   }

   public static Engine getInstance() {
      return INSTANCE;
   }

   /** Step 1 of AugPort.install: everything the modules' constructors may touch. */
   void createCore() {
      this.yawPitchHelper = new PlayerRotationHandler();
      this.rotationController = new RotationController("gale");
      this.settingManager = new SettingManager();
      ClientManagers.rotationController = this.rotationController;
      ClientManagers.settingManager = this.settingManager;
   }

   /** Step 2: the modules (the manager registers itself before it builds any module). */
   void createModules() {
      this.moduleManager = new ModuleManager();
   }

   public void setModuleManager(ModuleManager manager) {
      this.moduleManager = manager;
      ClientManagers.moduleManager = manager;
   }

   public String getName() {
      return "Gale";
   }

   public String getVersion() {
      return "b4.23.3";
   }

   public String getUsername() {
      Minecraft mc = Minecraft.getMinecraft();
      return mc.getSession() == null ? "" : mc.getSession().getUsername();
   }

   public int getClientColor() {
      return this.clientColor;
   }

   public ModuleManager getModuleManager() {
      return this.moduleManager;
   }

   public SettingManager getSettingManager() {
      return this.settingManager;
   }

   public CommandManager getCommandManager() {
      return this.commandManager;
   }

   public YawPitchHelper getYawPitchHelper() {
      return this.yawPitchHelper;
   }

   public RotationController getRotationController() {
      return this.rotationController;
   }

   public ClickGuiScreen getClickGui() {
      return this.clickGui;
   }

   public MouseWheelTracker getMouseWheelTracker() {
      return this.mouseWheelTracker;
   }

   public boolean isConfigEditingEnabled() {
      return true;
   }

   public static byte[] longToBytes(long l, long unused) {
      byte[] bytes = new byte[8];
      for (int i = 7; i >= 0; i--) {
         bytes[i] = (byte)((int)(l & 255L));
         l >>= 8;
      }

      return bytes;
   }
}
