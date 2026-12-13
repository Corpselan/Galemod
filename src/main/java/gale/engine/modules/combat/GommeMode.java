package gale.engine.modules.combat;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's GommeMode, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with GommeMode switched off (or, where noted, use Gale's equivalent).
 */
public class GommeMode extends Module {

   public GommeMode() {
      super("GommeMode");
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
