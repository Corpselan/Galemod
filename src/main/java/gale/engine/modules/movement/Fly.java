package gale.engine.modules.movement;

import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;

/**
 * Stand-in for Augustus's Fly, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Fly switched off (or, where noted, use Gale's equivalent).
 */
public class Fly extends Module {
   public final BooleanValue disableAura = new BooleanValue("DisableAura", true);

   public Fly() {
      super("Fly");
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
