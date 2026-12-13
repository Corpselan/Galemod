package gale.engine.modules.movement;

import gale.engine.modules.Module;
import gale.engine.settings.DoubleValue;

/**
 * Stand-in for Augustus's Timer, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Timer switched off (or, where noted, use Gale's equivalent).
 */
public class Timer extends Module {
   public final DoubleValue time = new DoubleValue("Time", 1.0, 0.1, 10.0, 2);

   public Timer() {
      super("Timer");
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
