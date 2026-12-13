package gale.engine.modules.modes.clicking;

import net.minecraft.util.MovingObjectPosition;
import gale.engine.ClientManagers;
import gale.engine.events.EventClick;
import gale.engine.modules.combat.helper.ClickModuleContext;
import gale.engine.settings.RandomizedRangeSettings;
import gale.engine.settings.SettingVisibilityCondition;
import gale.engine.utils.math.DefaultRandomGenerator;
import java.security.SecureRandom;
import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;
import gale.engine.settings.SettingGroup;
import gale.engine.settings.DoubleValue;

public class DeviationClickPatternMode extends AbstractClickPatternMode {
   private final RandomizedRangeSettings deviationCPS;
   private final BooleanValue deviationDoubleClick;
   private final DoubleValue deviationAirMultiplier;
   private long nextClickTimeMs;

   public DeviationClickPatternMode(Module module, SettingGroup doubleValue) {
       super(module, doubleValue, "Deviation");
      this.nextClickTimeMs = 0L;
      RandomizedRangeSettings randomizedRangeSettings = (new RandomizedRangeSettings(module, "DeviationCPS", 13.0, 20.0, 0.0, 40.0, 0, doubleValue)).withoutNotInARow();
      String str = "MaxCPS";
      this.deviationCPS = (RandomizedRangeSettings)randomizedRangeSettings.withRangeNames("MinCPS", str).withVisibility(() -> this.isSelected());
      this.deviationDoubleClick = (BooleanValue)((BooleanValue)new BooleanValue(module, "DeviationDoubleClick", true, doubleValue).withDisplayName("DoubleClick")).withVisibility(() -> this.isSelected());
      this.deviationAirMultiplier = new DoubleValue(module, "DeviationAirMultiplier", 0.4, 0.0, 1.0, 2, doubleValue).named("AirMultiplier").visibleWhen(() -> this.isSelected());
   }

   @Override
   public int computeClicks(EventClick event) {
      float minValue = (float)this.deviationCPS.getMinValue();
      float maxValue = (float)this.deviationCPS.getMaxValue();
      float f = (minValue + maxValue) / 2.0F;
      float f2 = (maxValue - minValue) / 6.0F;
      long l = System.currentTimeMillis();

      int n;
      for (n = 0; this.nextClickTimeMs < l; n++) {
         double d = (double)((int)(1000.0F / (float)((double)f + (double)f2 * new SecureRandom().nextGaussian())));
         if (mc.objectMouseOver == null || mc.objectMouseOver.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY) {
            d /= this.deviationAirMultiplier.getValue();
         }

         this.nextClickTimeMs = this.nextClickTimeMs + Math.min((long)d, 1000L);
      }

      if (!this.deviationDoubleClick.getValue() && n > 1) {
         n = 1;
      }

      if (ClientManagers.moduleManager.smartClicking.isSuppressingClicks()) {
         n = 0;
      }

      return ((ClickModuleContext)this.parentModule).applyHitReduction(n);
   }

   @Override
   public void onTick2() {
   }

   @Override
   public void updateEventSubscriptions() {
   }

   @Override
   public void onEnable() {
      this.nextClickTimeMs = System.currentTimeMillis();
   }

   @Override
   public void onDisable() {
   }

   public void resetNextClickTime() {
      this.nextClickTimeMs = System.currentTimeMillis() - (long)DefaultRandomGenerator.instance.nextInt2((byte)0, (byte)45);
   }

}
