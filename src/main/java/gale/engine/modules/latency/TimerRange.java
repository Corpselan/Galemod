package gale.engine.modules.latency;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's TimerRange, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with TimerRange switched off (or, where noted, use Gale's equivalent).
 */
public class TimerRange extends Module {
   public int fastAttackScore;

   public TimerRange() {
      super("TimerRange");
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
