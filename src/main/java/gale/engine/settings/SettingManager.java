package gale.engine.settings;

import java.util.ArrayList;

/** Augustus's list of every setting (Augustus used it for its config files; the port keeps the list for lookups). */
public class SettingManager {
   private final ArrayList settings = new ArrayList();

   public void registerSetting(Setting setting) {
      this.settings.add(setting);
   }

   public ArrayList getSettings() {
      return this.settings;
   }
}
