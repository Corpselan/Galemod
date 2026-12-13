package gale.engine.modules.movement;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's Speed, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Speed switched off (or, where noted, use Gale's equivalent).
 */
public class Speed extends Module {

   public Speed() {
      super("Speed");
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
