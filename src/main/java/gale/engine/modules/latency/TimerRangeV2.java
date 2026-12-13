package gale.engine.modules.latency;

import gale.engine.modules.Module;
import net.minecraft.util.AxisAlignedBB;

/** Stand-in for Augustus's TimerRangeV2 (not ported): the ported modules only read these members, as with it switched off. */
public class TimerRangeV2 extends Module {
   public boolean hasPredictedTargetBox() {
      return false;
   }

   public AxisAlignedBB getPredictedTargetBox() {
      return null;
   }

   public TimerRangeV2() {
      super("TimerRangeV2");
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
