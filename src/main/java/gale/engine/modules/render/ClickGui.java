package gale.engine.modules.render;

import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.ColorSetting;
import java.awt.Color;

/**
 * Stand-in for Augustus's ClickGui, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with ClickGui switched off (or, where noted, use Gale's equivalent).
 */
public class ClickGui extends Module {
   public final ColorSetting enabledColor = new ColorSetting(this, "EnabledColor", new Color(64, 160, 255));
   public final ColorSetting disabledColor = new ColorSetting(this, "DisabledColor", new Color(170, 170, 170));
   public final ColorSetting headerColor = new ColorSetting(this, "HeaderColor", new Color(30, 30, 30));
   public final ColorSetting hoverTextColor = new ColorSetting(this, "HoverTextColor", new Color(255, 255, 255));
   public final ColorSetting textColor = new ColorSetting(this, "TextColor", new Color(230, 230, 230));
   public final BooleanValue settingDescriptions = new BooleanValue("SettingDescriptions", false);

   public ClickGui() {
      super("ClickGui");
   }

   @Override
   public void onEnable() {
   }

   @Override
   public void onDisable() {
   }

   @Override
   public void updateEventSubscriptions() {
   }
}
