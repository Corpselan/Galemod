package gale.engine.modules.misc;

import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;

/**
 * Stand-in for Augustus's Debug, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Debug switched off (or, where noted, use Gale's equivalent).
 */
public class Debug extends Module {
   public BooleanValue devToggleF = new BooleanValue("DevToggleF", false);
   public BooleanValue devToggleI = new BooleanValue("DevToggleI", false);
   public final BooleanValue lostHitDebug = new BooleanValue("LostHitDebug", false);

   public Debug() {
      super("Debug");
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
