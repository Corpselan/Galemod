package gale.engine.modules.legit;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's SmartClicking, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with SmartClicking switched off (or, where noted, use Gale's equivalent).
 */
public class SmartClicking extends Module {
   public boolean isSuppressingClicks() {
      return false;
   }

   public SmartClicking() {
      super("SmartClicking");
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
