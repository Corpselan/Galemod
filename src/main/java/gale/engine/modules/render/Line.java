package gale.engine.modules.render;

import gale.engine.modules.Module;
import gale.engine.settings.BlurShadowSettings;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.ColorSetting;
import gale.engine.settings.DoubleValue;
import java.awt.Color;

/**
 * Stand-in for Augustus's Line, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Line switched off (or, where noted, use Gale's equivalent).
 */
public class Line extends Module {
   public final BooleanValue activateAuraLine = new BooleanValue("ActivateAuraLine", false);
   public final ColorSetting color2 = new ColorSetting(this, "Color2", new Color(41, 146, 222));
   public final DoubleValue auraLineWidth = new DoubleValue("AuraLineWidth", 2.0, 0.5, 10.0, 1);
   public final DoubleValue auraLineTime = new DoubleValue("AuraLineTime", 1000.0, 0.0, 5000.0, 0);
   public BlurShadowSettings blurShadowSettings;
   public final BooleanValue displayLegitimateRotations = new BooleanValue("DisplayLegitimateRotations", false);
   public java.util.ArrayList rotationLineAngles = new java.util.ArrayList();
   public java.util.ArrayList rotationLineEyePositions = new java.util.ArrayList();
   public java.util.ArrayList rotationLineTimestamps = new java.util.ArrayList();

   public Line() {
      super("Line");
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
