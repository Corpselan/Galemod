package gale.engine.modules.render;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's CustomClientColor, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with CustomClientColor switched off (or, where noted, use Gale's equivalent).
 */
public class CustomClientColor extends Module {

   public CustomClientColor() {
      super("CustomClientColor");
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
