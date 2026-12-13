package gale.engine.modules.latency;

import gale.engine.modules.Module;
import gale.engine.settings.BooleanValue;

/**
 * Stand-in for Augustus's Blink, which the Augustus port does not include: the ported modules only read these
 * members, and they behave as with Blink switched off (or, where noted, use Gale's equivalent).
 */
public class Blink extends Module {
   public final BooleanValue disableKillAura = new BooleanValue("DisableKillAura", true);

   public Blink() {
      super("Blink");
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
