package gale.engine.modules.combat;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's Test, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Test switched off (or, where noted, use Gale's equivalent).
 */
public class Test extends Module {

   public Test() {
      super("Test");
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
