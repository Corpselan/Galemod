package gale.engine.modules.render;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's Child, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Child switched off (or, where noted, use Gale's equivalent).
 */
public class Child extends Module {

   public Child() {
      super("Child");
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
