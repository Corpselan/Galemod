package gale.engine.modules.player;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's AutoEnderPearl, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with AutoEnderPearl switched off (or, where noted, use Gale's equivalent).
 */
public class AutoEnderPearl extends Module {

   public AutoEnderPearl() {
      super("AutoEnderPearl");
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
