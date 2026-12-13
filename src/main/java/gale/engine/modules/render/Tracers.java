package gale.engine.modules.render;

import gale.engine.modules.Module;

/**
 * Stand-in for Augustus's Tracers, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Tracers switched off (or, where noted, use Gale's equivalent).
 */
public class Tracers extends Module {
   public float cameraEyeHeight = 1.62F;

   public Tracers() {
      super("Tracers");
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
