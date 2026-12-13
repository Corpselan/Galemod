package gale.engine.modules.combat;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's Criticals, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Criticals switched off (or, where noted, use Gale's equivalent).
 */
public class Criticals extends Module {

   public Criticals() {
      super("Criticals");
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
