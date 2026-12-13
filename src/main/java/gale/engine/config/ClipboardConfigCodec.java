package gale.engine.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gale.engine.modules.AbstractFeature;
import gale.engine.modules.Module;
import gale.engine.settings.Setting;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.property.ConfigProperty;
import gale.engine.utils.ChatUtil;
import gale.engine.utils.UnaryFunction;
import net.minecraft.client.gui.GuiScreen;

/**
 * Augustus's clipboard import / export of module and group settings, as plain JSON
 * ({"ModuleOrCategoryName": name, "Values": {...}}, the same shape Augustus reads; its encrypted form is not
 * written). {@link #applyModuleValues} is what Scaffold's presets use.
 */
public class ClipboardConfigCodec {
   private static final FeatureListJsonCodec CODEC = new FeatureListJsonCodec();

   /** Applies a module's "Values" object (same shape as a clipboard export) without touching the clipboard. */
   public static boolean applyModuleValues(Module module, JsonObject values, UnaryFunction filter) {
      try {
         CODEC.setFeatures2(new Module[]{module});
         return CODEC.deserializeFromObject(values, true, filter);
      } catch (Exception e) {
         e.printStackTrace();
         return false;
      }
   }

   public static boolean importModule(Module module) {
      try {
         JsonObject json = new JsonParser().parse(GuiScreen.getClipboardString()).getAsJsonObject();
         if (!json.has("ModuleOrCategoryName") || !json.has("Values") || !json.get("Values").isJsonObject()) {
            return false;
         }

         String name = json.get("ModuleOrCategoryName").getAsString();
         if (!name.equals(module.getName2())) {
            return false;
         }

         return applyModuleValues(module, json.getAsJsonObject("Values"), property -> !"M_T".equals(((ConfigProperty)property).getName()));
      } catch (Exception e) {
         return false;
      }
   }

   public static boolean exportModule(Module module) {
      try {
         CODEC.setFeatures2(new Module[]{module});
         JsonObject values = CODEC.serializeToObject(property -> true);
         JsonObject json = new JsonObject();
         json.addProperty("ModuleOrCategoryName", module.getName2());
         json.add("Values", values);
         GuiScreen.setClipboardString(json.toString());
         ChatUtil.sendChat3("Exported " + module.getName2() + " to clipboard");
         return true;
      } catch (Exception e) {
         return false;
      }
   }

   public static boolean importSettingGroup(Module module, SettingGroup group, String text) {
      try {
         JsonObject json = new JsonParser().parse(text).getAsJsonObject();
         if (!json.has("ModuleOrCategoryName") || !json.has("Values") || !json.get("Values").isJsonObject()) {
            return false;
         }

         if (!json.get("ModuleOrCategoryName").getAsString().equals(group.getName())) {
            return false;
         }

         return applyModuleValues(module, json.getAsJsonObject("Values"), property -> belongsToGroup(group, (ConfigProperty)property));
      } catch (Exception e) {
         return false;
      }
   }

   public static boolean importSettingGroupFromClipboard(Module module, SettingGroup group) {
      try {
         return importSettingGroup(module, group, GuiScreen.getClipboardString());
      } catch (Exception e) {
         return false;
      }
   }

   public static boolean exportSettingGroup(Module module, SettingGroup group) {
      try {
         CODEC.setFeatures2(new Module[]{module});
         JsonObject values = CODEC.serializeToObject(property -> belongsToGroup(group, (ConfigProperty)property));
         JsonObject json = new JsonObject();
         json.addProperty("ModuleOrCategoryName", group.getName());
         json.add("Values", values);
         GuiScreen.setClipboardString(json.toString());
         ChatUtil.sendChat3("Exported " + group.getDisplayName() + " to clipboard");
         return true;
      } catch (Exception e) {
         return false;
      }
   }

   private static Boolean belongsToGroup(SettingGroup group, ConfigProperty property) {
      return property.getFeatureBase() instanceof Module && !(property instanceof AbstractFeature)
         ? false
         : property == group
            || property.getFeatureBase() == group
            || property instanceof Setting && isNestedSetting((Setting)property, group)
            || property.getFeatureBase() instanceof Setting && isNestedSetting((Setting)property.getFeatureBase(), group);
   }

   private static boolean isNestedSetting(Setting setting, SettingGroup group) {
      for (Object child : group.getChildren()) {
         Setting other = (Setting)child;
         if (other instanceof SettingGroup && isNestedSetting(setting, (SettingGroup)other)) {
            return true;
         }

         if (setting.getName().equals(other.getName())) {
            return true;
         }
      }

      return false;
   }
}
